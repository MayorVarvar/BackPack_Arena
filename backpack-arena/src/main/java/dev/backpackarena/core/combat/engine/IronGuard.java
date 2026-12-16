package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.model.AbilityDef;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Танк: прибавляет броню и на время отражает в атакующего долю урона, который броня поглотила. */
final class IronGuard implements HeroAbility {

    static final String REFLECT = "reflect";
    static final double NO_REFLECT = 0;

    private static final String ARMOR = "armor";
    private static final double DEFAULT_ARMOR = 15;
    private static final String DURATION = "duration";
    private static final double DEFAULT_DURATION = 4;

    private final BattleState state;
    private final BattleJournal journal;

    IronGuard(@NotNull BattleState state, @NotNull BattleJournal journal) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    @Override
    public void cast(@NotNull Fighter owner) {
        AbilityDef ability = owner.ability();
        double gained = owner.gainArmor(ability.param(ARMOR, DEFAULT_ARMOR));
        double duration = ability.param(DURATION, DEFAULT_DURATION);
        owner.reflectUntil(state.now() + duration);

        journal.record(owner.side(), owner.side(), Type.ABILITY, gained, 0, ability.name(),
                "+" + fmt(gained) + CombatText.ARMOR + " " + CombatText.REFLECT + fmt(duration) + "с",
                ability.name() + ": +" + fmt(gained) + " брони, " + fmt(duration) + " с отражает "
                        + CombatText.pct(ability.param(REFLECT, NO_REFLECT)) + " урона, поглощённого бронёй",
                false);
    }
}
