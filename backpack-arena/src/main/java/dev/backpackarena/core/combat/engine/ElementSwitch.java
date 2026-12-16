package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.model.AbilityDef;
import dev.backpackarena.core.model.EffectDef.Action;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;

/** Маг: способность меняет стихию — огонь или лёд, а удары оружием накладывают Ожог или Холод. */
final class ElementSwitch implements HeroAbility {

    private static final String BURN = "burn";
    private static final String CHILL = "chill";
    private static final double DEFAULT_STACKS = 1;

    private final BattleJournal journal;

    ElementSwitch(@NotNull BattleJournal journal) {
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    @Override
    public void cast(@NotNull Fighter owner) {
        owner.switchElement();
        AbilityDef ability = owner.ability();
        journal.record(owner.side(), owner.side(), Type.ABILITY, 0, 0, ability.name(),
                owner.fire() ? "огонь " + CombatText.BURN : "лёд " + CombatText.CHILL,
                ability.name() + ": "
                        + (owner.fire() ? "огонь — удары оружием дают Ожог" : "лёд — удары оружием дают Холод"),
                false);
    }

    /** Удар оружием мага накладывает стихию; возвращает пометку для строки удара («+1♨»), если стаки прибавились. */
    @NotNull
    Optional<String> infuse(@NotNull Fighter attacker, @NotNull Fighter target) {
        AbilityDef ability = attacker.ability();
        Action element = attacker.fire() ? Action.BURN : Action.CHILL;
        double gained = attacker.fire()
                ? target.addStatus(Status.BURN, ability.param(BURN, DEFAULT_STACKS) + attacker.stats().burnBonus())
                : target.addStatus(Status.CHILL, ability.param(CHILL, DEFAULT_STACKS) + attacker.stats().chillBonus());
        if (gained <= 0) return Optional.empty();

        String token = CombatText.token(element, gained);
        journal.record(attacker.side(), target.side(), Type.STATUS, gained, 0, ability.name(), token,
                ability.name() + ": " + CombatText.words(element, gained) + " → " + target.name(), true);
        return Optional.of(token);
    }
}
