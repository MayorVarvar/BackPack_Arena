package dev.backpackarena.plugin.match;

import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatSimulator;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.gui.Controls;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.gui.ResultsMenu;
import dev.backpackarena.plugin.match.replay.BattleReplayer;
import dev.backpackarena.plugin.match.stage.MatchStage;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.session.SessionManager;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Бой раунда: готовность → расчёт → отсчёт и показ → итоги и подготовка следующего раунда. */
public final class MatchBattles {

    private static final String REPLAY_SPEED_KEY = "replay-speed";
    private static final double DEFAULT_REPLAY_SPEED = 1.5;
    private static final String BATTLE_START_DELAY_KEY = "battle-start-delay";
    private static final long DEFAULT_BATTLE_START_DELAY = 30L;
    private static final String READY_STATUS = "готов к бою";
    private static final int BOT_SIDE = 1;

    private final BackpackArenaPlugin plugin;
    private final SessionManager sessions;
    private final MatchRegistry registry;
    private final MatchStages stages;
    private final MatchMenus menus;
    private final BattleSpeedService speed;
    private final RoundResolver rounds;
    private final Consumer<Match> finishMatch;

    MatchBattles(@NotNull BackpackArenaPlugin plugin, @NotNull SessionManager sessions, @NotNull MatchRegistry registry,
                 @NotNull MatchStages stages, @NotNull MatchMenus menus, @NotNull BattleSpeedService speed,
                 @NotNull RoundResolver rounds, @NotNull Consumer<Match> finishMatch) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.stages = Objects.requireNonNull(stages, "stages");
        this.menus = Objects.requireNonNull(menus, "menus");
        this.speed = Objects.requireNonNull(speed, "speed");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.finishMatch = Objects.requireNonNull(finishMatch, "finishMatch");
    }

    /** Игрок готов к бою; в тренировке или когда готовы оба — бой начинается. */
    public void ready(@NotNull Player player) {
        menus.plan(player, 0);
    }

    public void confirm(@NotNull Player player) {
        PlayerSession session = sessions.get(player);
        if (session == null || session.match().ended() || session.inBattle() || session.ready()) return;

        if (MatchMenus.choicePending(session)) {
            menus.openShop(player);
            return;
        }

        session.stashHand();
        session.setReady(true);
        plugin.tutorial().on(player, TutorialService.Trigger.FIGHT);

        Match match = session.match();
        int side = match.players().indexOf(session);
        match.stages().forEach(stage -> stage.setStatus(side, READY_STATUS));
        player.closeInventory();

        if (match.mode() == Match.Mode.TRAINING || match.allReady()) {
            start(match);
            return;
        }
        Controls.render(player, session);
        Msg.info(player, "Вы готовы. Ждём соперника…");
        match.opponentOf(session).map(PlayerSession::player)
                .ifPresent(other -> Msg.info(other, player.getName() + " готов к бою."));
    }

    private void start(Match match) {
        // сид выбран заранее: бот этого раунда уже показан в магазине («Соперник»)
        long seed = match.seed();
        match.rollSeed();

        RunState run = match.players().get(0).run();
        FighterSpec left = FighterSpec.of(run);
        RunState opponent = match.mode() == Match.Mode.TRAINING
                ? TrainingBots.forRound(run, seed) : match.players().get(1).run();
        FighterSpec right = FighterSpec.of(opponent);
        for (var stage : match.stages()) stage.setBackpacks(run.grid(), opponent.grid());
        CombatResult result = CombatSimulator.simulate(left, right, run.content().combat(), seed);
        if (match.mode() == Match.Mode.TRAINING) showBotFighter(match, right, result);

        FighterSpec[] fighters = {left, right};
        BattleReplayer replayer = new BattleReplayer(result, enterBattle(match, fighters),
                plugin.getConfig().getDouble(REPLAY_SPEED_KEY, DEFAULT_REPLAY_SPEED),
                run.content().combat().fatigueStart(), match.stages(), () -> finish(match, result, fighters));
        replayer.setMultiplier(speed.sharedBy(match));
        registry.startReplay(match, replayer);
        sendSpeedButtons(match, replayer.multiplier());

        // отсчёт идёт в будке; на поле боя (камера экрана боя) — только когда он закончился
        long delay = plugin.getConfig().getLong(BATTLE_START_DELAY_KEY, DEFAULT_BATTLE_START_DELAY);
        replayer.start(plugin, delay, () -> lockScenes(match));
    }

    private void finish(Match match, CombatResult result, FighterSpec[] fighters) {
        registry.finishReplay(match);
        if (match.ended()) return;

        for (PlayerSession session : match.players()) {
            if (session.scene() != null) plugin.scenes().showResults(session.scene());
        }

        Map<PlayerSession, RoundReport> reports = new HashMap<>();
        for (int side = 0; side < match.players().size(); side++) {
            PlayerSession session = match.players().get(side);
            reports.put(session, rounds.resolve(session, side, result, fighters[1 - side]));
        }

        if (match.players().stream().anyMatch(s -> s.run().isFinished())) {
            finishMatch.accept(match);
            for (PlayerSession session : match.players()) {
                Player player = session.player();
                if (player != null) new ResultsMenu(plugin, player, session, reports.get(session)).open();
            }
            return;
        }
        // Бот сыгранного раунда остаётся на сцене до закрытия итогов.
        for (PlayerSession session : match.players()) {
            prepareNextRound(session, reports.get(session));
        }
    }

    /** Выборы следующего раунда (реликвия, уникальный предмет) и меню итогов. */
    private void prepareNextRound(PlayerSession session, RoundReport report) {
        RunState run = session.run();
        if (run.isRelicRound()) session.setRelicChoices(MatchChoices.rollRelics(run));
        if (run.isUniqueRound()) {
            List<ItemDef> uniques = run.offerUniques();
            if (uniques.isEmpty() && session.player() != null) {
                Msg.info(session.player(), "Уникальных предметов для выбора не осталось.");
            }
        }

        Player player = session.player();
        if (player == null) return;

        menus.later(player, session, () -> {
            new ResultsMenu(plugin, player, session, report).open();
            plugin.tutorial().on(player, TutorialService.Trigger.BATTLE_END);
        });
    }

    private static void showBotFighter(Match match, FighterSpec bot, CombatResult result) {
        for (MatchStage stage : match.stages()) {
            stage.setHero(BOT_SIDE, bot.name(), bot.hero(), result.maxHp()[BOT_SIDE]);
        }
    }

    /** Игроки переходят в бой; возвращает зрителей показа. */
    private static List<BattleReplayer.Viewer> enterBattle(Match match, FighterSpec[] fighters) {
        List<BattleReplayer.Viewer> viewers = new ArrayList<>();
        for (int side = 0; side < match.players().size(); side++) {
            PlayerSession session = match.players().get(side);
            session.setInBattle(true);
            viewers.add(new BattleReplayer.Viewer(session.uuid(), side, session.scene() != null));

            Player player = session.player();
            if (player == null) continue;

            FighterSpec enemy = fighters[1 - side];
            player.closeInventory();
            Msg.info(player, "Раунд " + session.run().round() + ": против " + enemy.name()
                    + " (" + enemy.hero().name() + ", предметов: " + enemy.items().size() + ")");
        }
        return viewers;
    }

    private void sendSpeedButtons(Match match, double current) {
        for (PlayerSession session : match.players()) {
            Player player = session.player();
            if (player != null) player.sendMessage(speed.buttons(current));
        }
    }

    private void lockScenes(Match match) {
        for (PlayerSession session : match.players()) {
            if (session.scene() != null) plugin.scenes().lock(session.scene());
        }
    }
}
