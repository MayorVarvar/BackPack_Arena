package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.model.AbilityDef;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.EffectDef.Action;
import dev.backpackarena.core.model.EffectDef.Trigger;
import dev.backpackarena.core.model.WeaponStats;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Рой: на время выпускает пчёл — питомцев, которые бьют без выносливости и травят Ядом. */
final class Swarm implements HeroAbility {

    private static final String BEE = "Пчела";
    private static final double BEE_ACCURACY = 0.85;
    private static final String COUNT = "count";
    private static final double DEFAULT_COUNT = 2;
    private static final String DURATION = "duration";
    private static final double DEFAULT_DURATION = 6;
    private static final String DAMAGE_MIN = "damage-min";
    private static final double DEFAULT_DAMAGE_MIN = 2;
    private static final String DAMAGE_MAX = "damage-max";
    private static final double DEFAULT_DAMAGE_MAX = 3;
    private static final String INTERVAL = "interval";
    private static final double DEFAULT_INTERVAL = 1.5;
    private static final String POISON = "poison";
    private static final double DEFAULT_POISON = 1;

    private final BattleState state;
    private final BattleJournal journal;

    Swarm(@NotNull BattleState state, @NotNull BattleJournal journal) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    @Override
    public void cast(@NotNull Fighter owner) {
        AbilityDef ability = owner.ability();
        int count = (int) ability.param(COUNT, DEFAULT_COUNT);
        double duration = ability.param(DURATION, DEFAULT_DURATION);
        WeaponStats sting = new WeaponStats(ability.param(DAMAGE_MIN, DEFAULT_DAMAGE_MIN),
                ability.param(DAMAGE_MAX, DEFAULT_DAMAGE_MAX), ability.param(INTERVAL, DEFAULT_INTERVAL), 0,
                BEE_ACCURACY, 0, false, true);
        EffectDef poison = new EffectDef(Trigger.ON_HIT, Action.POISON, ability.param(POISON, DEFAULT_POISON), 1, 0, 0);
        for (int i = 0; i < count; i++) {
            Attacker bee = Attacker.temporary(BEE, sting, state.now() + duration);
            bee.addOnHit(poison);
            owner.arsenal().add(bee);
        }

        journal.record(owner.side(), owner.side(), Type.ABILITY, count, 0, ability.name(),
                "пчёл ×" + count + " на " + fmt(duration) + "с",
                ability.name() + ": " + count + " пчёл на " + fmt(duration) + " с", false);
    }
}
