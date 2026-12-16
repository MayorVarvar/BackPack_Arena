package dev.backpackarena.plugin.match;

import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.gui.Msg;
import dev.backpackarena.plugin.match.journal.CombatJournal;
import dev.backpackarena.plugin.match.journal.FightStats;
import dev.backpackarena.plugin.session.PlayerSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** Итог боя для одного игрока: крафт рядом лежащих ингредиентов, золото, жизни и отчёт раунда. */
final class RoundResolver {

    private final MatchRegistry registry;

    RoundResolver(@NotNull MatchRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** @param side 0 — левый боец боя, 1 — правый */
    @NotNull
    RoundReport resolve(
            @NotNull PlayerSession session, int side, @NotNull CombatResult result, @NotNull FighterSpec enemy) {
        RunState run = session.run();
        EconomyConfig economy = run.content().economy();
        RunState.Outcome outcome = outcomeFor(result, side);
        int playedRound = run.round();
        // Берём раскладку боя до крафта: новая снасть заработает только со следующего боя.
        var cast = run.fishing().prepare(run.grid());
        List<String> crafted = craftAfterBattle(run);

        int routeGold = run.decisions().reward(outcome);
        int goldBefore = run.gold();
        var fishing = run.finishRound(outcome, cast);
        if (session.match().mode() == Match.Mode.TRAINING) run.decisions().afterTrainingRound(playedRound);
        session.setInBattle(false);
        session.setReady(false);
        registry.recordFight(session.uuid(), new CombatJournal.Fight(result, side, playedRound));

        int goldTotal = run.gold() - goldBefore;
        int goldBase = run.isFinished() ? 0 : economy.income(run.round(), false, 0);
        int goldWin = run.isFinished() || outcome != RunState.Outcome.WIN ? 0 : economy.winBonus() + routeGold;
        int goldStreak = Math.max(0, goldTotal - goldBase - goldWin);

        Player player = session.player();
        if (player != null) {
            announce(player, run, outcome, crafted);
            if (routeGold > 0 && !run.isFinished()) Msg.good(player, "Награда за маршрут: +" + routeGold + " зол.");
            if (fishing != null) Msg.info(player, "Рыбалка · " + RoundReport.fishingLabel(fishing));
        }

        return new RoundReport(playedRound, outcome, enemy.name(), enemy.hero().name(), result.duration(),
                FightStats.of(result, side), FightStats.of(result, 1 - side), result.finalHp()[side],
                result.maxHp()[side], run.streak(), goldBase, goldWin, goldStreak, crafted, fishing);
    }

    private static RunState.Outcome outcomeFor(CombatResult result, int side) {
        if (result.isDraw()) return RunState.Outcome.DRAW;

        return result.winner() == side ? RunState.Outcome.WIN : RunState.Outcome.LOSS;
    }

    /** Рецепты срабатывают после боя: «ингредиенты → результат» для каждого. */
    private static List<String> craftAfterBattle(RunState run) {
        List<String> crafted = new ArrayList<>();
        for (CraftingEngine.Match match : CraftingEngine.findMatches(run.grid(), run.recipes())) {
            String parts = String.join(" + ", match.pieces().stream().map(p -> p.item().def().name()).toList());
            if (run.decisions().reserveShield(match)) continue;
            crafted.add(parts + " → " + CraftingEngine.apply(run, match).def().name());
        }
        return crafted;
    }

    private static void announce(Player player, RunState run, RunState.Outcome outcome, List<String> crafted) {
        switch (outcome) {
            case WIN -> Msg.good(player, "Победа! Побед: " + run.wins() + "/" + run.content().economy().winsToFinish());
            case LOSS -> Msg.bad(player, "Поражение. Осталось жизней: " + run.lives());
            case DRAW -> Msg.info(player, "Ничья.");
        }
        crafted.forEach(line -> Msg.good(player, "Крафт: " + line));

        ItemInstance present = run.giftItem();
        if (present != null && !run.isFinished()) {
            Msg.good(player, "Дар «" + run.gift().name() + "» принёс предмет: " + present.def().name() + " — в хранилище.");
        }
        CombatJournal.offer(player);
    }
}
