package dev.backpackarena.plugin.match;

import dev.backpackarena.core.collection.CardDrops;
import dev.backpackarena.core.economy.MatchReward;
import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.core.quest.QuestConfig;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.storage.PlayerProfile;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Награды за матч в профиль: валюта, кубки, сундуки, задания, опыт героя — и сообщение игроку. */
final class MatchRewards {

    static final String XP_PER_LEVEL_KEY = "xp-per-level";
    static final int DEFAULT_XP_PER_LEVEL = 100;

    private static final float ARENA_SOUND_VOLUME = 0.8f;
    private static final float ARENA_SOUND_PITCH = 1f;

    private final BackpackArenaPlugin plugin;

    /** Что изменилось в профиле — для сообщения игроку. */
    private record Granted(int coins, int trophies, Map<Rarity, Integer> cards, List<String> chests,
                           List<ArenaDef> arenas, int questsReadyBefore, int questsReady,
                           int heroLevelBefore, int heroLevel) {
    }

    MatchRewards(@NotNull BackpackArenaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** Выдаёт награду один раз за матч; сохраняет профиль и запись матча. */
    void grant(@NotNull Match match, @NotNull PlayerSession session) {
        RunState run = session.run();
        if (!run.markRewarded()) return;

        MatchReward reward = MatchReward.of(run);
        plugin.database().loadProfile(session.uuid(), session.name(), profile -> {
            Granted granted = apply(profile, run, reward, match.mode());
            plugin.database().saveMatch(profile, match.id().value().toString(), run.hero().id(), match.mode().name(),
                    run.wins(), run.losses(), run.round() - 1, reward.xp(), reward.gems());

            Player player = session.player();
            if (player != null) announce(player, profile, run, reward, granted);
        });
    }

    /**
     * Победитель матча. Досрочный выход: в дуэли победил оставшийся. Иначе — набравший победы или
     * переживший соперника.
     */
    static boolean isWinner(@NotNull Match match, @NotNull PlayerSession session, @Nullable PlayerSession leaver) {
        if (leaver != null) return session != leaver && match.mode() != Match.Mode.TRAINING;

        RunState run = session.run();
        if (run.wins() >= run.content().economy().winsToFinish()) return true;

        boolean outlived = match.opponentOf(session).map(other -> other.run().lives() <= 0).orElse(false);
        return outlived && run.lives() > 0;
    }

    private Granted apply(PlayerProfile profile, RunState run, MatchReward reward, Match.Mode mode) {
        ProgressionConfig progression = run.content().progression();
        String heroId = run.hero().id();
        int heroLevelBefore = progression.heroLevel(profile.heroXp(heroId));

        profile.recordMatch(heroId, run.wins(), run.losses(), reward.xp(), reward.gems(), reward.cards());
        Map<Rarity, Integer> cards = profile.lastCards();
        profile.vault().addPickaxes(reward.pickaxes());
        if (reward.flawless(run)) profile.addFlawless();

        String today = LocalDate.now().toString();
        MetaConfig meta = run.content().meta();
        int coinsBefore = profile.wallet().coins();
        int trophiesBefore = profile.wallet().trophies();
        List<String> chests = profile.wallet().recordMatch(meta, run.wins(), reward.fullRun(), today, mode == Match.Mode.DUEL);
        int coins = profile.wallet().coins() - coinsBefore;

        List<ArenaDef> arenas = run.content().arenas().reached(trophiesBefore, profile.wallet().trophies());
        for (ArenaDef arena : arenas) {
            if (arena.rewardChest() != null && meta.chest(arena.rewardChest()) != null) {
                profile.wallet().addChest(arena.rewardChest());
            }
        }
        int trophies = profile.wallet().trophies() - trophiesBefore;

        QuestConfig quests = run.content().quests();
        int questsReadyBefore = readyQuests(profile, quests);
        profile.quests().recordMatch(quests, run.wins(), reward.fullRun(), trophies, run.itemsBought(),
                run.itemsCrafted(), run.giftsPicked(), run.relicsPicked(), today, profile.questSalt());
        int questsReady = readyQuests(profile, quests);

        int heroLevel = progression.heroLevel(profile.heroXp(heroId));
        return new Granted(coins, trophies, cards, chests, arenas, questsReadyBefore, questsReady,
                heroLevelBefore, heroLevel);
    }

    private void announce(Player player, PlayerProfile profile, RunState run, MatchReward reward, Granted granted) {
        String split = granted.cards().isEmpty() ? "" : " (" + CardDrops.describe(granted.cards()) + ")";
        int level = profile.level(plugin.getConfig().getInt(XP_PER_LEVEL_KEY, DEFAULT_XP_PER_LEVEL));
        Msg.good(player, "Награда: +" + granted.coins() + " монет, +" + granted.trophies() + " кубков, +"
                + reward.xp() + " опыта, +" + reward.gems() + " самоцветов, +" + reward.pickaxes() + " кирок, +"
                + reward.cards() + " карт" + split + ". Уровень: " + level);

        MetaConfig meta = run.content().meta();
        granted.arenas().forEach(arena -> announceArena(player, run, meta, arena));

        if (granted.questsReady() > granted.questsReadyBefore()) {
            Msg.good(player, "Квесты: наград можно забрать — " + granted.questsReady()
                    + ". Главное меню → «Квесты» / «Сезон».");
        }
        for (String chest : granted.chests()) {
            MetaConfig.ChestDef def = meta.chest(chest);
            Msg.good(player, "Путь побед: получен " + (def != null ? def.name() : chest)
                    + " — откройте в меню «Сундуки».");
        }
        if (granted.heroLevel() > granted.heroLevelBefore()) {
            announceHeroLevel(player, run, granted.heroLevel());
        }
    }

    private static void announceArena(Player player, RunState run, MetaConfig meta, ArenaDef arena) {
        MetaConfig.ChestDef chest = arena.rewardChest() != null ? meta.chest(arena.rewardChest()) : null;
        List<String> opened = arena.items().stream()
                .filter(id -> run.content().items().containsKey(id))
                .map(id -> run.content().item(id).name())
                .toList();

        String reward = chest != null ? ". Награда: " + chest.name() + " — в «Сундуках»." : ".";
        Msg.good(player, "Новая арена: " + arena.name() + "! Открыты предметы: " + String.join(", ", opened) + reward);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, ARENA_SOUND_VOLUME, ARENA_SOUND_PITCH);
    }

    private static void announceHeroLevel(Player player, RunState run, int heroLevel) {
        ProgressionConfig.HeroLevel info = run.content().progression().levelInfo(heroLevel);
        String text = info != null && !info.text().isEmpty() ? ": " + info.text() : "";
        Msg.good(player, run.hero().name() + " достиг " + heroLevel + " уровня" + text + "!");
    }

    private static int readyQuests(PlayerProfile profile, QuestConfig quests) {
        return profile.quests().readyCount(quests) + profile.quests().levelsReady(quests);
    }
}
