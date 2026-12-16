package dev.backpackarena.plugin.storage;

import dev.backpackarena.core.collection.CardDrops;
import dev.backpackarena.core.collection.CollectionConfig;
import dev.backpackarena.core.collection.MetaVault;
import dev.backpackarena.core.collection.UpgradeCost;
import dev.backpackarena.core.meta.Achievements;
import dev.backpackarena.core.meta.MetaWallet;
import dev.backpackarena.core.meta.Reward;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.quest.QuestBook;
import dev.backpackarena.core.quest.QuestConfig;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Прогресс игрока вне матча. Изменяется только в главном потоке, сохраняется асинхронно. */
public final class PlayerProfile {

    /** Доли редкостей карт из наград (collection.yml); обновляются при загрузке контента. */
    private static volatile Map<Rarity, Double> cardWeights = CollectionConfig.DEFAULT.getCardWeights();

    public static void setCardWeights(Map<Rarity, Double> weights) {
        cardWeights = Map.copyOf(weights);
    }

    private final UUID uuid;
    private String name;
    private int xp;
    private int gems;
    /** Карточки старого формата (без редкости): при загрузке раскладываются по редкостям. */
    private int cards;
    private MetaVault vault = new MetaVault();
    /** Карты последнего начисления по редкостям — для экрана наград. */
    private Map<Rarity, Integer> lastCards = Map.of();
    private int matches;
    private int wins;
    private int losses;
    private int bestWins;
    private boolean tutorialDone;
    private int flawless;
    private final Set<String> achievements = new HashSet<>();
    private MetaWallet wallet = new MetaWallet();
    private QuestBook quests = new QuestBook();
    private final Map<String, Integer> heroXp = new HashMap<>();
    private final Set<String> unlockedHeroes = new HashSet<>();
    private final Map<String, Integer> itemLevels = new HashMap<>();

    public PlayerProfile(UUID uuid, String name, int xp, int gems, int cards, int matches, int wins, int losses,
                         int bestWins) {
        this.uuid = uuid;
        this.name = name;
        this.xp = xp;
        this.gems = gems;
        this.cards = cards;
        this.matches = matches;
        this.wins = wins;
        this.losses = losses;
        this.bestWins = bestWins;
    }

    public static PlayerProfile fresh(UUID uuid, String name) {
        return new PlayerProfile(uuid, name, 0, 0, 0, 0, 0, 0, 0);
    }

    /** Независимая копия для записи в фоновом потоке. */
    public PlayerProfile copy() {
        PlayerProfile c = new PlayerProfile(uuid, name, xp, gems, cards, matches, wins, losses, bestWins);
        c.heroXp.putAll(heroXp);
        c.unlockedHeroes.addAll(unlockedHeroes);
        c.itemLevels.putAll(itemLevels);
        c.tutorialDone = tutorialDone;
        c.flawless = flawless;
        c.achievements.addAll(achievements);
        c.wallet = wallet.copy();
        c.quests = quests.copy();
        c.vault = vault.copy();
        return c;
    }

    public void recordMatch(String hero, int roundWins, int roundLosses, int xpGain, int gemsGain, int cardsGain) {
        matches++;
        wins += roundWins;
        losses += roundLosses;
        bestWins = Math.max(bestWins, roundWins);
        xp += Math.max(0, xpGain);
        addGems(gemsGain);
        addCards(cardsGain);
        heroXp.merge(hero, Math.max(0, xpGain), Integer::sum);
    }

    /** Полный забег без единого проигранного боя. */
    public void addFlawless() {
        flawless++;
    }

    public int flawless() {
        return flawless;
    }

    /** Боёв всего (раундов): победы + поражения. */
    public int fights() {
        return wins + losses;
    }

    /** Тратит самоцветы; false — не хватает (баланс не уходит в минус). */
    public boolean spendGems(int amount) {
        if (amount < 0 || gems < amount) return false;
        gems -= amount;
        return true;
    }

    // ---------------------------------------------------------------- достижения

    /** Счётчики профиля для достижений. */
    public Map<Achievements.Stat, Integer> achievementStats(Collection<HeroDef> heroes, QuestConfig questCfg) {
        Map<Achievements.Stat, Integer> s = new EnumMap<>(Achievements.Stat.class);
        s.put(Achievements.Stat.MATCHES, matches);
        s.put(Achievements.Stat.FIGHT_WINS, wins);
        s.put(Achievements.Stat.BEST_RUN, bestWins);
        s.put(Achievements.Stat.FLAWLESS, flawless);
        s.put(Achievements.Stat.TROPHIES, wallet.trophies());
        s.put(Achievements.Stat.HEROES, (int) heroes.stream().filter(this::hasHero).count());
        s.put(Achievements.Stat.UPGRADES, itemLevels.values().stream().mapToInt(l -> Math.max(0, l - 1)).sum());
        s.put(Achievements.Stat.SEASON_LEVEL, questCfg.season().level(quests.seasonXp()));
        return s;
    }

    public Set<String> achievements() {
        return Set.copyOf(achievements);
    }

    /** Забирает достижение: монеты в кошелёк; false — уже забрано или не достигнуто. */
    public boolean claimAchievement(Achievements.Def def, Map<Achievements.Stat, Integer> stats) {
        if (achievements.contains(def.id()) || stats.getOrDefault(def.stat(), 0) < def.target()) return false;
        achievements.add(def.id());
        wallet.addCoins(def.coins());
        return true;
    }

    void setFlawless(int flawless) {
        this.flawless = flawless;
    }

    void putAchievements(String encoded) {
        if (encoded == null) return;
        for (String id : encoded.split(",")) {
            if (!id.isBlank()) {
                achievements.add(id.trim());
            }
        }
    }

    String encodeAchievements() {
        return String.join(",", achievements);
    }

    /** Монеты, кубки, сундуки, таймеры — экономика вне матча. */
    public MetaWallet wallet() {
        return wallet;
    }

    /** Зачисляет карточки и самоцветы награды (монеты кошелёк зачисляет сам). */
    public void apply(Reward reward) {
        addCards(reward.cards());
        addGems(reward.gems());
    }

    /** Задания, сезон, испытания, дар. */
    public QuestBook quests() {
        return quests;
    }

    void setQuests(QuestBook quests) {
        this.quests = quests;
    }

    /** Свой набор ежедневных заданий у каждого игрока. */
    public long questSalt() {
        return uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
    }

    /** Зачисляет награду квеста: монеты, карточки, самоцветы и сундуки (в «Мои сундуки»). */
    public void grant(QuestConfig.QuestReward r) {
        wallet.addCoins(r.coins());
        addCards(r.cards());
        addGems(r.gems());
        for (String chest : r.chests()) {
            wallet.addChest(chest);
        }
    }

    public void addGems(int amount) {
        gems = (int) Math.min(Integer.MAX_VALUE, (long) gems + Math.max(0, amount));
    }

    void setWallet(MetaWallet wallet) {
        this.wallet = wallet;
    }

    public int level(int xpPerLevel) {
        return 1 + xp / Math.max(1, xpPerLevel);
    }

    // ---------------------------------------------------------------- герои

    public boolean hasHero(HeroDef hero) {
        return hero.unlockGems() <= 0 || unlockedHeroes.contains(hero.id());
    }

    /** Открывает героя за самоцветы; false — не хватает (баланс не уходит в минус). */
    public boolean unlockHero(HeroDef hero) {
        if (hasHero(hero)) return true;
        if (gems < hero.unlockGems()) return false;
        gems -= hero.unlockGems();
        unlockedHeroes.add(hero.id());
        return true;
    }

    public int heroXp(String hero) {
        return heroXp.getOrDefault(hero, 0);
    }

    // ---------------------------------------------------------------- улучшения предметов

    public int itemLevel(String item) {
        return itemLevels.getOrDefault(item, 1);
    }

    public Map<String, Integer> itemLevels() {
        return Map.copyOf(itemLevels);
    }

    /** Хватает карт редкости и монет на улучшение. */
    public boolean canAfford(UpgradeCost cost) {
        return cost != null && vault.cards(cost.getRarity()) >= cost.getCards() && wallet.coins() >= cost.getCoins();
    }

    /** Повышает уровень предмета на 1 за карты его редкости и монеты; false — не хватает. */
    public boolean upgradeItem(String item, UpgradeCost cost) {
        if (!canAfford(cost)) return false;
        vault.spendCards(cost.getRarity(), cost.getCards());
        wallet.spendCoins(cost.getCoins());
        itemLevels.put(item, itemLevel(item) + 1);
        return true;
    }

    // ---------------------------------------------------------------- карты, кирки, артефакты

    /** Карты, кирки, найденные артефакты, предложения дня. */
    public MetaVault vault() {
        return vault;
    }

    void setVault(MetaVault vault) {
        this.vault = vault;
    }

    /** Начисляет {@code count} карт: редкость каждой — по долям collection.yml. */
    public Map<Rarity, Integer> addCards(int count) {
        if (count <= 0) return Map.of();
        Map<Rarity, Integer> split = CardDrops.split(count, cardWeights, ThreadLocalRandom.current());
        vault.addCards(split);
        lastCards = split;
        return split;
    }

    /** Карты последнего начисления по редкостям (экран наград). */
    public Map<Rarity, Integer> lastCards() {
        return lastCards;
    }

    /** Старые карточки без редкости → карты редкостей (один раз, при загрузке профиля). */
    void migrateLegacyCards() {
        if (cards > 0) {
            Random rng = new Random(uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits());
            vault.addCards(CardDrops.split(cards, cardWeights, rng));
            cards = 0;
        }
    }

    /** Для базы: карточки старого формата (после загрузки — 0). */
    int legacyCards() {
        return cards;
    }

    // ---------------------------------------------------------------- обучение

    public boolean tutorialDone() {
        return tutorialDone;
    }

    /** Отмечает обучение пройденным; награда карточками — только в первый раз. */
    public boolean completeTutorial(int rewardCards) {
        if (tutorialDone) return false;
        tutorialDone = true;
        addCards(rewardCards);
        return true;
    }

    // ---------------------------------------------------------------- для базы

    void setTutorialDone(boolean done) {
        this.tutorialDone = done;
    }


    void putHero(String hero, int xp, boolean unlocked) {
        heroXp.put(hero, xp);
        if (unlocked) {
            unlockedHeroes.add(hero);
        }
    }

    void putItemLevel(String item, int level) {
        itemLevels.put(item, level);
    }

    Map<String, Integer> heroXpMap() {
        return heroXp;
    }

    Set<String> unlockedHeroes() {
        return unlockedHeroes;
    }

    public UUID uuid() {
        return uuid;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int xp() {
        return xp;
    }

    public int gems() {
        return gems;
    }

    /** Карт всего, всех редкостей. */
    public int cards() {
        return vault.totalCards() + cards;
    }

    public int matches() {
        return matches;
    }

    public int wins() {
        return wins;
    }

    public int losses() {
        return losses;
    }

    public int bestWins() {
        return bestWins;
    }
}
