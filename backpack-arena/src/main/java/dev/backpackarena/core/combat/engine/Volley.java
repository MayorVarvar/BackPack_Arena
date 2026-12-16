package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.model.AbilityDef;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Лучница: серия стрел; каждая стрела сильнее за каждое оружие дальнего боя в рюкзаке. */
final class Volley implements HeroAbility {

    private static final String ARROW = "Стрела";
    private static final double ARROW_ACCURACY = 0.85;
    private static final String ARROWS = "arrows";
    private static final double DEFAULT_ARROWS = 3;
    private static final String DAMAGE = "damage";
    private static final double DEFAULT_DAMAGE = 3;
    private static final String PER_RANGED = "per-ranged";
    private static final double DEFAULT_PER_RANGED = 1;
    private static final String CRIT = "crit";
    private static final double NO_CRIT_BONUS = 0;

    private final BattleState state;
    private final BattleJournal journal;
    private final DamageDealer damage;

    Volley(@NotNull BattleState state, @NotNull BattleJournal journal, @NotNull DamageDealer damage) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.damage = Objects.requireNonNull(damage, "damage");
    }

    @Override
    public void cast(@NotNull Fighter owner) {
        Fighter target = state.enemyOf(owner);
        AbilityDef ability = owner.ability();
        int arrows = (int) ability.param(ARROWS, DEFAULT_ARROWS);
        double perArrow = ability.param(DAMAGE, DEFAULT_DAMAGE)
                + owner.arsenal().rangedWeapons() * ability.param(PER_RANGED, DEFAULT_PER_RANGED);
        // строка способности идёт первой, а сколько стрел попало — известно только после залпа
        int abilityIndex = journal.record(owner.side(), target.side(), Type.ABILITY, 0, 0, ability.name(), "", "",
                false);

        int hits = 0;
        double total = 0;
        for (int i = 0; i < arrows && target.alive(); i++) {
            if (state.roll() >= ARROW_ACCURACY + owner.stats().accuracyBonus()) {
                journal.record(owner.side(), target.side(), Type.MISS, 0, 0, ARROW, "", "Стрела: промах", true);
                continue;
            }
            total += shoot(owner, target, perArrow).dealt();
            hits++;
        }
        journal.amend(abilityIndex, hits + "/" + arrows + " · " + fmt(total) + CombatText.HIT,
                ability.name() + ": " + hits + " из " + arrows + " стрел попали, " + fmt(total) + " урона");
    }

    private Damage shoot(Fighter owner, Fighter target, double perArrow) {
        double amount = perArrow;
        boolean crit = state.roll() < owner.stats().critChance() + owner.ability().param(CRIT, NO_CRIT_BONUS);
        if (crit) amount *= owner.stats().critMultiplier();

        Damage dealt = damage.deal(target, amount, owner);
        journal.record(owner.side(), target.side(), crit ? Type.CRIT : Type.HIT, dealt.dealt(), dealt.absorbed(),
                ARROW, "", "Стрела → " + target.name() + ": " + (crit ? "КРИТ " : "") + fmt(dealt.dealt()) + " урона",
                true);
        damage.logReflection(target, owner, dealt);
        return dealt;
    }
}
