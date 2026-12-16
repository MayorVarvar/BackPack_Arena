package dev.backpackarena.core.combat.engine;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Ход стороны за один тик: оглушение → способность → таймеры предметов → атаки. Ускорение и Холод
 * меняют скорость таймеров и атак, но не способности.
 */
final class FighterTurn {

    private final BattleState state;
    private final Abilities abilities;
    private final EffectApplier effects;
    private final AttackResolver attacks;

    FighterTurn(@NotNull BattleState state, @NotNull Abilities abilities, @NotNull EffectApplier effects,
                @NotNull AttackResolver attacks) {
        this.state = Objects.requireNonNull(state, "state");
        this.abilities = Objects.requireNonNull(abilities, "abilities");
        this.effects = Objects.requireNonNull(effects, "effects");
        this.attacks = Objects.requireNonNull(attacks, "attacks");
    }

    void take(@NotNull Fighter fighter) {
        take(fighter, null);
    }

    void take(@NotNull Fighter fighter, BattleForecast preview) {
        double tick = state.config().tick();
        if (fighter.stunned()) {
            fighter.sitOutStun(tick);
            return;
        }

        Fighter enemy = state.enemyOf(fighter);
        double seconds = tick * fighter.speed();
        if (fighter.abilityReady(tick)) abilities.cast(fighter);

        for (TimedEffect timed : fighter.arsenal().timers()) {
            if (state.now() <= fighter.spec().delay(timed.itemIndex()) + 1e-8) continue;
            if (timed.ready(seconds)) {
                if (preview != null) preview.note(timed.itemIndex(), state.now(), 0);
                effects.apply(fighter, enemy, timed.effect(), timed.source(), Origin.TIMER, timed.itemIndex());
            }
        }
        for (Attacker attacker : fighter.arsenal().active(state.now())) {
            // Задержка измеряется в секундах боя. После неё таймер всегда идёт с обычной скоростью.
            if (state.now() <= fighter.spec().delay(attacker.itemIndex()) + 1e-8) continue;
            if (!attacker.ready(seconds)) continue;
            if (preview != null) {
                double cost = attacker.weapon().pet() ? 0 : attacker.weapon().stamina();
                preview.note(attacker.itemIndex(), state.now(), cost - fighter.stamina());
            }

            attacks.attack(fighter, attacker);
            if (!enemy.alive() || !fighter.alive()) return;
        }
    }
}
