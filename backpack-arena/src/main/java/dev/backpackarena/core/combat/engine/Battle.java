package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.FighterSpec;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Один бой от начала до конца. Порядок тика: реген → статусы и усталость (раз в status-interval) →
 * ход каждой стороны ({@link FighterTurn}). Стороны ходят первыми по очереди, чтобы ни у одной не было
 * преимущества. Запускается через {@code CombatSimulator}.
 */
public final class Battle {

    private static final int DRAW = -1;
    /** Доли здоровья ближе этого считаются равными: время вышло — ничья. */
    private static final double SAME_HEALTH = 1e-9;

    private final BattleState state;
    private final BattleJournal journal;
    private final BattleOpening opening;
    private final StatusTicker statuses;
    private final FighterTurn turn;

    public Battle(@NotNull FighterSpec left, @NotNull FighterSpec right, @NotNull CombatConfig config, long seed) {
        Objects.requireNonNull(left, "left");
        Objects.requireNonNull(right, "right");
        this.state = new BattleState(left, right, config, seed);
        this.journal = new BattleJournal(state);
        DamageDealer damage = new DamageDealer(state, journal);
        EffectApplier effects = new EffectApplier(state, journal, damage);
        Abilities abilities = new Abilities(state, journal, damage);
        AttackResolver attacks = new AttackResolver(state, journal, damage, effects, abilities);
        this.opening = new BattleOpening(state, journal, effects);
        this.statuses = new StatusTicker(state, journal, damage);
        this.turn = new FighterTurn(state, abilities, effects, attacks);
    }

    @NotNull
    public CombatResult run() {
        opening.open();

        CombatConfig config = state.config();
        int ticks = (int) Math.round(config.maxDuration() / config.tick());
        int statusEvery = Math.max(1, (int) Math.round(config.statusInterval() / config.tick()));
        for (int tick = 1; tick <= ticks; tick++) {
            state.setNow(tick * config.tick());
            state.fighters().forEach(fighter -> fighter.regenerate(config.tick()));
            if (tick % statusEvery == 0) statuses.tick(tick);
            takeTurns(tick);
            if (!state.bothAlive()) break;
        }
        return finish();
    }

    BattleForecast preview() {
        BattleForecast result = new BattleForecast();
        Fighter player = state.fighter(BattleState.LEFT);
        CombatConfig config = state.config();
        opening.open();
        int statusEvery = Math.max(1, (int) Math.round(config.statusInterval() / config.tick()));
        result.sample(player);
        int ticks = (int) Math.round(BattleForecast.HORIZON / config.tick());
        for (int tick = 1; tick <= ticks; tick++) {
            state.setNow(tick * config.tick());
            player.regenerate(config.tick());
            if (tick % statusEvery == 0) statuses.tick(tick);
            opening.activateDelayed(player);
            turn.take(player, result);
            result.sample(player);
        }
        return result;
    }

    private void takeTurns(int tick) {
        for (Fighter fighter : state.fighters()) opening.activateDelayed(fighter);
        int first = tick % 2;
        for (int i = 0; i < 2; i++) {
            Fighter fighter = state.fighter((first + i) % 2);
            if (state.bothAlive()) turn.take(fighter);
        }
    }

    private CombatResult finish() {
        Fighter left = state.fighter(BattleState.LEFT);
        Fighter right = state.fighter(BattleState.RIGHT);
        int winner = winner(left, right);
        String outcome = winner == DRAW ? "Ничья" : "Победа: " + state.fighter(winner).name();
        journal.record(BattleJournal.NOBODY, BattleJournal.NOBODY, Type.END, 0, 0, "", "", outcome, false);
        return new CombatResult(winner, state.now(), journal.events(),
                new double[]{left.remainingHealth(), right.remainingHealth()},
                new double[]{left.stats().maxHealth(), right.stats().maxHealth()},
                new String[]{left.name(), right.name()});
    }

    private static int winner(Fighter left, Fighter right) {
        if (!left.alive() && !right.alive()) return DRAW;
        if (!right.alive()) return left.side();
        if (!left.alive()) return right.side();

        // время вышло — побеждает тот, у кого больше доля здоровья
        double leftShare = left.healthShare();
        double rightShare = right.healthShare();
        if (Math.abs(leftShare - rightShare) < SAME_HEALTH) return DRAW;

        return leftShare > rightShare ? left.side() : right.side();
    }
}
