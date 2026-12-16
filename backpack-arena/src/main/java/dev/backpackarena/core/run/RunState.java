package dev.backpackarena.core.run;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.progression.Loadout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Состояние одного участника в матче: герой, золото, жизни, рюкзак, хранилище, магазин.
 * Прогресс вне матча ({@link Loadout}) фиксируется при старте: уровень героя даёт бонусы,
 * уровни предметов получают все новые экземпляры.
 */
public final class RunState {

    private final String ownerName;
    private final HeroDef hero;
    private final GameContent content;
    private final BackpackGrid grid = new BackpackGrid();
    private final List<ItemInstance> storage = new ArrayList<>();
    private final List<RelicDef> relics = new ArrayList<>();
    private final Shop shop;
    private final Random random;
    private final RunDecisions decisions = new RunDecisions(this);

    public RunDecisions decisions() { return decisions; }

    private final Fishing fishing = new Fishing();
    private final Loadout loadout;
    private final Map<String, Double> heroBonuses;
    private final Set<String> banished = new HashSet<>();
    private final RunGift gifts = new RunGift(this);
    private final UniqueChoice uniques = new UniqueChoice(this);

    private int nextInstanceId = 1;
    private int gold;
    private int lives;
    private int wins;
    private int losses;
    private int round = 1;
    private int streak;
    private boolean wonLast;
    private int hammerUses;
    private int banishUses;
    private boolean rewarded;
    private int itemsBought;
    private int itemsCrafted;
    private int relicsPicked;

    public RunState(String ownerName, HeroDef hero, GameContent content, Random random) {
        this(ownerName, hero, content, random, Loadout.NONE);
    }

    public RunState(String ownerName, HeroDef hero, GameContent content, Random random, Loadout loadout) {
        this.ownerName = ownerName;
        this.hero = hero;
        this.content = content;
        this.random = random;
        this.loadout = loadout;
        this.heroBonuses = Map.copyOf(content.progression().bonusesUpTo(loadout.heroLevel()));
        this.lives = content.economy().lives() + (int) heroBonus("lives");
        this.gold = content.economy().income(1, false, 0);
        this.shop = new Shop(this);
        giveStartingKit();
        shop.roll(true);
    }

    private void giveStartingKit() {
        for (String bagId : hero.startingBags()) {
            ItemInstance bag = newInstance(content.item(bagId));
            if (!grid.autoPlace(bag)) {
                storage.add(bag);
            }
        }
        for (String itemId : hero.startingItems()) {
            ItemInstance item = newInstance(content.item(itemId));
            if (!grid.autoPlace(item)) {
                storage.add(item);
            }
        }
    }

    /** Новый экземпляр предмета с уровнем улучшения игрока. */
    public ItemInstance newInstance(ItemDef def) {
        ItemInstance inst = new ItemInstance(nextInstanceId++, def);
        inst.setLevel(Math.min(loadout.itemLevel(def.id()), content.progression().upgrades().maxLevel()));
        return inst;
    }

    /** Определение предмета с учётом уровня улучшения экземпляра — так предмет сражается. */
    public ItemDef effective(ItemInstance inst) {
        return inst.def().atLevel(inst.level(), content.progression().upgrades().bonusPerLevel());
    }

    /** Кладёт предмет в хранилище, если есть место. */
    public boolean addToStorage(ItemInstance inst) {
        if (storage.size() >= content.economy().storageSize()) return false;
        storage.add(inst);
        return true;
    }

    public boolean hasStorageSpace() {
        return storage.size() < content.economy().storageSize();
    }

    public Fishing fishing() {
        return fishing;
    }

    /** Итог боя: обновляет жизни/победы, начисляет доход, открывает новый раунд. */
    public Fishing.Result finishRound(Outcome outcome) {
        return finishRound(outcome, fishing.prepare(grid));
    }

    public Fishing.Result finishRound(Outcome outcome, Fishing.Cast cast) {
        switch (outcome) {
            case WIN -> {
                wins++;
                streak = wonLast ? streak + 1 : 1;
                wonLast = true;
            }
            case LOSS -> {
                losses++;
                lives--;
                streak = 0;
                wonLast = false;
            }
            case DRAW -> {
                streak = 0;
                wonLast = false;
            }
        }
        int routeGold = decisions.reward(outcome);
        round++;
        if (!isFinished()) {
            addGold(content.economy().income(round, wonLast, streak) + routeGold);
            shop.startRound();
            gifts.applyShop();
            return fishing.resolve(this, cast);
        }
        return null;
    }

    public boolean isFinished() {
        return lives <= 0 || wins >= content.economy().winsToFinish();
    }

    public boolean isRelicRound() {
        return round == content.economy().relicRound() && relics.size() < content.economy().maxRelics();
    }

    // ---------------------------------------------------------------- дар сезона

    /**
     * Дары на выбор в начале матча: {@code choices} случайных из gifts.yml. Пусто — даров нет
     * или дар уже выбран.
     */
    public List<GiftDef> offerGifts() {
        return gifts.offer();
    }

    public List<GiftDef> giftChoices() {
        return gifts.choices();
    }

    /** Берёт дар из предложенных: он сразу действует в магазине этого раунда. */
    public GiftDef chooseGift(int index) {
        return gifts.choose(index);
    }

    /** Дар без выбора — боты и тесты. */
    public void setGift(GiftDef def) {
        gifts.set(def);
    }

    public GiftDef gift() {
        return gifts.gift();
    }

    /** Уровень дара в этом матче (из {@link Loadout}); 0 — дара нет. */
    public int giftLevel() {
        return gifts.level();
    }

    /** Свойства дара на его уровне; null — дара нет. */
    public GiftDef.Level giftStats() {
        return gifts.stats();
    }

    /** Предмет, который дар принёс в этом раунде (null — не приносил). */
    public ItemInstance giftItem() {
        return gifts.item();
    }

    /** Награду не теряем: в хранилище, а если оно полно — в рюкзак или в хранилище сверх лимита. */
    void keep(ItemInstance instance) {
        if (!addToStorage(instance) && !grid.autoPlace(instance)) storage.add(instance);
    }

    /** Реликвия в коллекцию матча (выбор в раунде реликвии). */
    public void addRelic(RelicDef relic) {
        relics.add(relic);
        relicsPicked++;
    }

    public int giftsPicked() {
        return gifts.picked();
    }

    public int relicsPicked() {
        return relicsPicked;
    }

    // ---------------------------------------------------------------- выбор уникального предмета

    /** Наступил раунд выбора уникального предмета, и выбор ещё не предлагался. */
    public boolean isUniqueRound() {
        return uniques.isRound();
    }

    /** Предлагает уникальные предметы героя и общие (без изгнанных). */
    public List<ItemDef> offerUniques() {
        return uniques.offer();
    }

    /** Единственный реролл выбора за unique-reroll-cost золота. */
    public Shop.Result rerollUniques() {
        return uniques.reroll();
    }

    /** Забирает выбранный уникальный предмет: в хранилище, а если оно полно — в рюкзак или сверх лимита. */
    public ItemInstance chooseUnique(int index) {
        return uniques.choose(index);
    }

    public List<ItemDef> uniqueChoices() {
        return uniques.choices();
    }

    public boolean uniqueRerolled() {
        return uniques.rerolled();
    }

    // ---------------------------------------------------------------- изгнание и прогресс

    /** Камень изгнания открыт уровнем аккаунта. */
    public boolean banishUnlocked() {
        return loadout.accountLevel() >= content.progression().banishLevel();
    }

    public int nextBanishCost() {
        return content.economy().banishCost(banishUses);
    }

    /** Отмечает изгнание; списание золота и замену предложений делает {@link Shop#banish}. */
    public void banish(String itemId) {
        banished.add(itemId);
        banishUses++;
    }

    public Set<String> banished() {
        return Collections.unmodifiableSet(banished);
    }

    /** Бонус уровня героя по ключу из progression.yml (0, если нет). */
    public double heroBonus(String key) {
        return heroBonuses.getOrDefault(key, 0.0);
    }

    public Map<String, Double> heroBonuses() {
        return heroBonuses;
    }

    public double saleChance() {
        return hero.saleChance() + heroBonus("sale-chance") + gifts.shop().sale();
    }

    public int maxLives() {
        return content.economy().lives() + (int) heroBonus("lives");
    }

    public Loadout loadout() {
        return loadout;
    }

    private List<RecipeDef> recipes;

    /**
     * Рецепты этого героя: результат — его предмет или общий. Чужие рецепты не срабатывают и не
     * подсказываются, даже если все ингредиенты общие.
     */
    public List<RecipeDef> recipes() {
        if (recipes == null) {
            List<RecipeDef> own = new ArrayList<>();
            for (RecipeDef r : content.recipes()) {
                ItemDef result = content.item(r.result());
                if (result != null && result.availableFor(hero.id())) {
                    own.add(r);
                }
            }
            recipes = List.copyOf(own);
        }
        return recipes;
    }

    public void addGold(int amount) {
        gold = Math.max(0, gold + amount);
    }

    /** Списывает золото; false — не хватает (баланс никогда не уходит в минус). */
    public boolean spend(int amount) {
        if (amount < 0 || gold < amount) return false;
        gold -= amount;
        return true;
    }

    /** Модификатор реликвий и дара по ключу (бонусы уровня героя — {@link #heroBonus}). */
    public double relicMod(String key) {
        double sum = 0;
        for (RelicDef r : relics) {
            sum += r.mod(key);
        }
        GiftDef.Level g = giftStats();
        if (g != null) {
            sum += g.modifiers().getOrDefault(key, 0.0);
        }
        return sum;
    }

    public enum Outcome { WIN, LOSS, DRAW }

    // ---------------------------------------------------------------- getters

    public String ownerName() {
        return ownerName;
    }

    public HeroDef hero() {
        return hero;
    }

    public GameContent content() {
        return content;
    }

    public BackpackGrid grid() {
        return grid;
    }

    public List<ItemInstance> storage() {
        return storage;
    }

    public List<RelicDef> relics() {
        return relics;
    }

    public Shop shop() {
        return shop;
    }

    public Random random() {
        return random;
    }

    public int gold() {
        return gold;
    }

    public int lives() {
        return lives;
    }

    public int wins() {
        return wins;
    }

    public int losses() {
        return losses;
    }

    public int round() {
        return round;
    }

    public int streak() {
        return streak;
    }

    public int hammerUses() {
        return hammerUses;
    }

    public void incrementHammerUses() {
        hammerUses++;
    }

    /** Счётчики для квестов: куплено в магазине и создано по рецептам за матч. */
    public void countBought() {
        itemsBought++;
    }

    public void countCrafted() {
        itemsCrafted++;
    }

    public int itemsBought() {
        return itemsBought;
    }

    public int itemsCrafted() {
        return itemsCrafted;
    }

    /** Отмечает выдачу награды; возвращает false, если награда уже выдавалась. */
    public boolean markRewarded() {
        if (rewarded) return false;
        rewarded = true;
        return true;
    }
}
