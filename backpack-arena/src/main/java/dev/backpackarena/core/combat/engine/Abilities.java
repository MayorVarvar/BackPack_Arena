package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.model.AbilityDef;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;

/** Способности героев по их типу из heroes.yml. */
final class Abilities {

    private final Map<AbilityDef.Type, HeroAbility> byType = new EnumMap<>(AbilityDef.Type.class);
    private final ElementSwitch elementSwitch;

    Abilities(@NotNull BattleState state, @NotNull BattleJournal journal, @NotNull DamageDealer damage) {
        this.elementSwitch = new ElementSwitch(journal);
        byType.put(AbilityDef.Type.IRON_GUARD, new IronGuard(state, journal));
        byType.put(AbilityDef.Type.ELEMENT_SWITCH, elementSwitch);
        byType.put(AbilityDef.Type.SWARM, new Swarm(state, journal));
        byType.put(AbilityDef.Type.VOLLEY, new Volley(state, journal, damage));
    }

    void cast(@NotNull Fighter owner) {
        byType.get(owner.ability().type()).cast(owner);
    }

    /** Стихия мага в ударе оружием; у остальных героев её нет. */
    @NotNull
    Optional<String> infuse(@NotNull Fighter attacker, @NotNull Fighter target) {
        if (attacker.ability().type() != AbilityDef.Type.ELEMENT_SWITCH) return Optional.empty();

        return elementSwitch.infuse(attacker, target);
    }
}
