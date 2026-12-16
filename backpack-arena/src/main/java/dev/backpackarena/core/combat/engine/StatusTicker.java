package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Раз в {@code status-interval}: Ожог и Яд ранят, Холод и Ускорение спадают, а с {@code fatigue-start}
 * обе стороны теряют здоровье от усталости — с каждым разом больше, чтобы бой не затягивался.
 */
final class StatusTicker {

    private static final String BURN = "Ожог";
    private static final String POISON = "Яд";
    private static final String FATIGUE = "Усталость";

    private final BattleState state;
    private final BattleJournal journal;
    private final DamageDealer damage;
    private final int fatigueStartTick;
    private int fatigueStacks;

    StatusTicker(@NotNull BattleState state, @NotNull BattleJournal journal, @NotNull DamageDealer damage) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.damage = Objects.requireNonNull(damage, "damage");
        CombatConfig config = state.config();
        this.fatigueStartTick = (int) Math.round(config.fatigueStart() / config.tick());
    }

    void tick(int tick) {
        for (Fighter fighter : state.fighters()) {
            burn(fighter);
            poison(fighter);
            fighter.addStatus(Status.CHILL, -state.config().chillDecay());
            fighter.addStatus(Status.HASTE, -state.config().hasteDecay());
        }
        if (tick >= fatigueStartTick) tire();
        journal.snapshot();
    }

    /** Ожог жжёт через броню и слабеет; в журнале это урон того, кто его наложил. */
    private void burn(Fighter fighter) {
        double stacks = fighter.status(Status.BURN);
        if (stacks <= 0) return;

        Damage dealt = damage.deal(fighter, stacks * state.config().burnDamage(), null);
        fighter.addStatus(Status.BURN, -state.config().burnDecay());
        journal.record(state.enemyOf(fighter).side(), fighter.side(), Type.DOT, dealt.dealt(), dealt.absorbed(), BURN,
                CombatText.BURN + fmt(stacks),
                "Ожог (" + fmt(stacks) + ") жжёт " + fighter.name() + ": " + fmt(dealt.dealt()) + " урона"
                        + (dealt.absorbed() > 0 ? " (" + fmt(dealt.absorbed()) + " в броню)" : ""), false);
    }

    /** Яд игнорирует броню и сам не спадает. */
    private void poison(Fighter fighter) {
        double stacks = fighter.status(Status.POISON);
        if (stacks <= 0) return;

        double dealt = stacks * state.config().poisonDamage();
        fighter.loseHealth(dealt);
        journal.record(state.enemyOf(fighter).side(), fighter.side(), Type.DOT, dealt, 0, POISON,
                CombatText.POISON + fmt(stacks),
                "Яд (" + fmt(stacks) + ") травит " + fighter.name() + ": " + fmt(dealt) + " урона мимо брони", false);
    }

    private void tire() {
        fatigueStacks++;
        for (Fighter fighter : state.fighters()) {
            double lost = state.config().fatigueDamage() * fatigueStacks;
            fighter.loseHealth(lost);
            journal.record(fighter.side(), fighter.side(), Type.FATIGUE, lost, 0, FATIGUE, "",
                    "Усталость: " + fighter.name() + " теряет " + fmt(lost) + " здоровья", false);
        }
    }
}
