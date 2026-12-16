package dev.backpackarena.plugin.match;

import dev.backpackarena.core.collection.ArtifactDig;
import dev.backpackarena.core.collection.ArtifactRules;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.Controls;
import dev.backpackarena.plugin.gui.HeroMenu;
import dev.backpackarena.plugin.gui.LobbyChoices;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.match.journal.CombatJournal;
import dev.backpackarena.plugin.match.replay.BattleReplayer;
import dev.backpackarena.plugin.match.stage.MatchStage;
import dev.backpackarena.plugin.session.InventorySnapshot;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.session.SessionManager;
import dev.backpackarena.plugin.session.SnapshotStore;
import dev.backpackarena.plugin.storage.PlayerProfile;
import dev.backpackarena.plugin.tutorial.TutorialService;
import net.kyori.adventure.text.Component;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Жизненный цикл матча: выбор героя → подготовка → бой → итоги → награды. Меню, управление, выборы,
 * сборки, бой, скорость боя, сцены и награды — в отдельных классах пакета; здесь вход и выход из матча.
 * Всё выполняется в главном потоке сервера.
 */
public final class MatchService implements Listener {

    private static final String SNAPSHOTS_FOLDER = "snapshots";
    private static final String TRAINING_ARENA = "training";
    /** Награда — только после сыгранного раунда: иначе её фармят, сразу выходя из дуэли со второго аккаунта. */
    private static final int FIRST_ROUND = 1;

    private final BackpackArenaPlugin plugin;
    private final SessionManager sessions;
    private final SnapshotStore snapshots;
    private final DuelQueue duelQueue = new DuelQueue();
    private final MatchRegistry registry = new MatchRegistry();
    private final MatchStages stages;
    private final MatchMenus menus;
    private final MatchControls controls;
    private final MatchChoices choices;
    private final MatchBuilds builds;
    private final BattleSpeedService speed;
    private final MatchRewards rewards;
    private final MatchBattles battles;

    public MatchService(@NotNull BackpackArenaPlugin plugin, @NotNull SessionManager sessions) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.snapshots = new SnapshotStore(plugin, new File(plugin.getDataFolder(), SNAPSHOTS_FOLDER));
        this.stages = new MatchStages(plugin);
        this.menus = new MatchMenus(plugin, sessions);
        this.controls = new MatchControls(plugin, this, menus);
        this.choices = new MatchChoices(menus);
        this.builds = new MatchBuilds(plugin, sessions, menus);
        this.speed = new BattleSpeedService(plugin, sessions, registry);
        this.rewards = new MatchRewards(plugin);
        this.battles = new MatchBattles(plugin, sessions, registry, stages, menus, speed,
                new RoundResolver(registry), this::settleFinalRound);
    }

    @NotNull
    public MatchMenus menus() {
        return menus;
    }

    @NotNull
    public MatchControls controls() {
        return controls;
    }

    @NotNull
    public MatchChoices choices() {
        return choices;
    }

    @NotNull
    public MatchBuilds builds() {
        return builds;
    }

    @NotNull
    public BattleSpeedService speed() {
        return speed;
    }

    @NotNull
    public MatchBattles battles() {
        return battles;
    }

    // ---------------------------------------------------------------- старт

    public void openHeroSelect(@NotNull Player player, @NotNull Match.Mode mode) {
        if (sessions.inMatch(player)) {
            Msg.bad(player, "Вы уже в матче. /ba leave — выйти.");
            return;
        }
        plugin.database().loadProfile(player.getUniqueId(), player.getName(), profile -> {
            if (player.isOnline()) new HeroMenu(plugin, player, mode, profile).open();
        });
    }

    public boolean inQueue(@NotNull Player player) {
        return duelQueue.contains(player.getUniqueId());
    }

    /** Прогресс игрока, с которым он входит в матч этим героем. */
    @NotNull
    public Loadout loadout(@NotNull PlayerProfile profile, @NotNull HeroDef hero) {
        GameContent content = plugin.content();
        ArtifactRules rules = content.collection().getArtifacts();
        Map<String, Integer> relicLevels = new HashMap<>();
        for (RelicDef relic : content.relics().values()) {
            relicLevels.put(relic.id(), ArtifactDig.level(relic, profile.vault(), rules));
        }

        int heroLevel = content.progression().heroLevel(profile.heroXp(hero.id()));
        int accountLevel = profile.level(
                plugin.getConfig().getInt(MatchRewards.XP_PER_LEVEL_KEY, MatchRewards.DEFAULT_XP_PER_LEVEL));
        return new Loadout(heroLevel, profile.itemLevels(), accountLevel,
                content.arenas().locked(profile.wallet().trophies()),
                profile.quests().giftLevels(content.quests()), relicLevels);
    }

    /** Открывает героя за самоцветы (кнопка в меню выбора героя). */
    public void unlockHero(@NotNull Player player, @NotNull PlayerProfile profile, @NotNull HeroDef hero) {
        if (profile.hasHero(hero)) return;

        if (!profile.unlockHero(hero)) {
            Msg.bad(player, "Не хватает самоцветов: нужно " + hero.unlockGems() + ", у вас " + profile.gems() + ".");
            return;
        }
        plugin.database().saveProfile(profile);
        Msg.good(player, "Герой открыт: " + hero.name() + " (−" + hero.unlockGems() + " самоцветов).");
    }

    public void pickHero(@NotNull Player player, @NotNull Match.Mode mode, @NotNull HeroDef hero) {
        plugin.database().loadProfile(player.getUniqueId(), player.getName(), profile -> {
            if (!player.isOnline() || sessions.inMatch(player)) return;
            if (!profile.hasHero(hero)) {
                Msg.bad(player, hero.name() + " ещё не открыт: " + hero.unlockGems() + " самоцветов.");
                return;
            }
            LobbyChoices.rememberHero(plugin, player, hero);
            start(player, mode, new HeroPick(hero, loadout(profile, hero), arenaOf(profile)));
        });
    }

    /** Активные матчи со сценой — для «Смотреть бои». */
    @NotNull
    public List<Match> watchable() {
        return registry.watchable();
    }

    /** Текущая арена игрока по кубкам: в её стиле строится экран боя. */
    private String arenaOf(PlayerProfile profile) {
        Arenas arenas = plugin.content().arenas();
        if (arenas.list().isEmpty()) return TRAINING_ARENA;

        return arenas.list().get(arenas.current(profile.wallet().trophies())).id();
    }

    private void start(Player player, Match.Mode mode, HeroPick pick) {
        if (sessions.inMatch(player) || !player.isOnline()) return;
        player.closeInventory();

        if (mode == Match.Mode.TRAINING) {
            startTraining(player, pick);
            return;
        }

        Optional<DuelQueue.Opponent> opponent = duelQueue.pollOpponent(player.getUniqueId(), mode, this::canPlay);
        if (opponent.isPresent()) {
            startDuel(player, pick, opponent.get(), mode);
            return;
        }
        duelQueue.join(player.getUniqueId(), pick, mode);
        Msg.info(player, "Режим «" + mode.displayName() + "». Вы в очереди (" + pick.hero().name() + "). Ждём соперника… /ba leave — отменить.");
    }

    private void startTraining(Player player, HeroPick pick) {
        // иначе игрок из очереди попадёт ещё и в дуэль, и снимок инвентаря перезапишется кнопками
        if (duelQueue.leave(player.getUniqueId())) Msg.info(player, "Вы вышли из очереди дуэлей.");

        Match match = new Match(Match.Mode.TRAINING);
        registry.add(match);
        join(player, pick, match, true);
        stages.create(match, List.of(pick.arena()));

        plugin.tutorial().on(player, TutorialService.Trigger.HERO_PICKED);
        Msg.good(player, "Тренировка началась! Герой: " + pick.hero().name() + ". Соперник — бот.");
        menus.openFirst(player);
    }

    private void startDuel(Player player, HeroPick pick, DuelQueue.Opponent opponent, Match.Mode mode) {
        Player other = Objects.requireNonNull(Bukkit.getPlayer(opponent.player()), "opponent is offline");
        Match match = new Match(mode);
        registry.add(match);
        join(other, opponent.pick(), match, true);
        join(player, pick, match, false);
        stages.create(match, List.of(opponent.pick().arena(), pick.arena()));

        Msg.good(other, "Соперник найден: " + player.getName() + " (" + pick.hero().name() + ")");
        Msg.good(player, "Соперник найден: " + other.getName() + " (" + opponent.pick().hero().name() + ")");
        menus.openFirst(other);
        menus.openFirst(player);
    }

    private boolean canPlay(UUID player) {
        Player online = Bukkit.getPlayer(player);
        return online != null && !sessions.inMatch(online);
    }

    /** Игрок входит в матч: снимок инвентаря (и на диск — на случай падения сервера), кнопки матча. */
    private void join(Player player, HeroPick pick, Match match, boolean firstSide) {
        // зритель чужого экрана боя сначала возвращается на место: снимок должен запомнить его, а не камеру
        plugin.scenes().unwatch(player);
        InventorySnapshot snapshot = InventorySnapshot.take(player);
        RunState run = new RunState(player.getName(), pick.hero(), plugin.content(), new Random(), pick.loadout());
        if (match.mode() == Match.Mode.TRAINING) run.shop().offerFishingKit();
        run.offerGifts(); // первым делом в матче — выбор дара сезона

        PlayerSession session = new PlayerSession(player, run, match, snapshot);
        match.addPlayer(session);
        sessions.put(session);
        snapshots.save(player.getUniqueId(), snapshot);

        player.getInventory().clear();
        player.setGameMode(GameMode.ADVENTURE);
        stages.spawn(firstSide).ifPresent(player::teleport);
        plugin.resourcePack().send(player);
        Controls.render(player, session);
    }

    // ---------------------------------------------------------------- завершение

    public void leave(@NotNull Player player) {
        if (duelQueue.leave(player.getUniqueId())) {
            Msg.info(player, "Вы вышли из очереди.");
            return;
        }
        PlayerSession session = sessions.get(player);
        if (session == null) {
            Msg.bad(player, "Вы не в матче.");
            return;
        }
        if (session.match().ended()) dismissFinalResults(session, false);
        else endMatch(session.match(), session);
    }

    /** Последний бой игрока (в этом или прошлом матче, до выхода с сервера). */
    @NotNull
    public Optional<CombatJournal.Fight> lastFight(@NotNull UUID player) {
        return registry.lastFight(player);
    }

    /** @param leaver игрок, покинувший матч досрочно (без награды), или null */
    private void endMatch(Match match, @Nullable PlayerSession leaver) {
        if (match.ended()) return;

        match.setEnded();
        registry.remove(match);
        registry.finishReplay(match).ifPresent(BattleReplayer::abort);
        match.stage().ifPresent(MatchStage::remove);
        closeScenes(match);

        for (PlayerSession session : match.players()) {
            closeSession(match, session, leaver);
        }
    }

    public void leaveRoundView(PlayerSession session) {
        if (session.scene() != null) plugin.scenes().leaveResults(session.scene());
        if (session.match().mode() == Match.Mode.TRAINING) stages.showBot(session.match());
    }

    private void settleFinalRound(Match match) {
        match.setEnded();
        match.players().forEach(session -> rewards.grant(match, session));
    }

    public void dismissFinalResults(PlayerSession session, boolean showSummary) {
        Match match = session.match();
        if (!match.ended() || sessions.get(session.uuid()) != session) return;
        if (session.scene() != null) {
            plugin.scenes().close(session.scene());
            session.setScene(null);
        }
        closeSession(match, session, null);
        if (match.players().stream().noneMatch(s -> sessions.get(s.uuid()) == s)) {
            registry.remove(match);
            match.stage().ifPresent(MatchStage::remove);
        }
        Player player = session.player();
        if (showSummary && player != null) {
            var run = session.run();
            var text = Component.text("Итоги забега\n\n" + run.hero().name() + "\n" + match.mode().displayName()
                    + "\n\nРаундов: " + (run.round() - 1) + "\nПобед: " + run.wins() + "\nПоражений: " + run.losses());
            var summary = new dev.backpackarena.results.RunSummary(run.hero().name(), match.mode().displayName(),
                    run.round() - 1, run.wins(), run.losses());
            player.openBook(net.kyori.adventure.inventory.Book.book(Component.text("Итоги забега"), Component.text("Арена"),
                    text.insertion(dev.backpackarena.results.RunSummary.MARKER + new com.google.gson.Gson().toJson(summary))));
        }
    }

    private void closeSession(Match match, PlayerSession session, @Nullable PlayerSession leaver) {
        sessions.remove(session.uuid());
        session.stashHand();
        boolean won = MatchRewards.isWinner(match, session, leaver);
        if (session != leaver && session.run().round() > FIRST_ROUND) rewards.grant(match, session);

        Player player = session.player();
        if (player == null) return;

        plugin.tutorial().matchClosed(player);
        session.snapshot().restore(player);
        snapshots.delete(session.uuid());
        plugin.lobby().give(player);
        announceEnd(player, match, session.run(), won);
    }

    private static void announceEnd(Player player, Match match, RunState run, boolean won) {
        Msg.info(player, "Матч окончен. Победы: " + run.wins() + ", поражения: " + run.losses()
                + ", раундов: " + (run.round() - 1) + ".");
        if (match.mode() == Match.Mode.TRAINING) return;

        if (won) {
            Msg.good(player, "Вы выиграли дуэль!");
        } else {
            Msg.bad(player, "Дуэль проиграна.");
        }
    }

    /** Экраны боя закрываются до возврата вещей: снимок вернёт игрока туда, откуда он пришёл. */
    private void closeScenes(Match match) {
        for (PlayerSession session : match.players()) {
            if (session.scene() == null) continue;

            plugin.scenes().close(session.scene());
            session.setScene(null);
        }
    }

    /** Остановка сервера: всем вернуть инвентари, награды не выдаются. */
    public void shutdown() {
        List<Match> matches = registry.active();
        registry.abortAll();
        for (Match match : matches) {
            match.setEnded();
            match.stage().ifPresent(MatchStage::remove);
            closeScenes(match);
            match.players().stream().filter(s -> sessions.get(s.uuid()) == s).forEach(this::returnInventory);
        }
        duelQueue.clear();
        snapshots.close();
    }

    private void returnInventory(PlayerSession session) {
        Player player = session.player();
        if (player != null) {
            session.snapshot().restore(player);
            snapshots.delete(session.uuid());
        }
        sessions.remove(session.uuid());
    }

    // ---------------------------------------------------------------- события

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        duelQueue.leave(player.getUniqueId());
        registry.forget(player.getUniqueId());

        PlayerSession session = sessions.get(player);
        if (session != null && session.match().ended()) dismissFinalResults(session, false);
        else if (session != null) endMatch(session.match(), session);
        plugin.database().forget(player.getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // сервер упал посреди матча: возвращаем вещи, сохранённые на диск при входе в матч
        InventorySnapshot lost = snapshots.load(player.getUniqueId());
        if (lost != null && !sessions.inMatch(player)) {
            lost.restore(player);
            snapshots.delete(player.getUniqueId());
            Msg.info(player, "Прошлый матч прервался — ваши вещи возвращены.");
        }
        plugin.database().loadProfile(player.getUniqueId(), player.getName(), profile -> profile.setName(player.getName()));
    }

    /** В матче вещи — это кнопки управления: они не должны выпадать при смерти. */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (sessions.inMatch(player)) {
            event.setKeepInventory(true);
            event.getDrops().clear();
        } else {
            event.getDrops().removeIf(plugin.lobby()::isLobbyItem);
        }
    }
}
