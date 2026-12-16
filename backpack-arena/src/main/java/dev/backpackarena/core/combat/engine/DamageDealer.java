package dev.backpackarena.core.combat.engine;

import static dev.backpackarena.core.combat.CombatText.fmt;

import dev.backpackarena.core.combat.CombatEvent.Type;
import dev.backpackarena.core.combat.CombatText;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Урон через броню и отражение «Железной стойки». */
final class DamageDealer {

    private static final String REFLECTION = "Отражение";

    private final BattleState state;
    private final BattleJournal journal;

    DamageDealer(@NotNull BattleState state, @NotNull BattleJournal journal) {
        this.state = Objects.requireNonNull(state, "state");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    /**
     * Наносит урон через броню цели. Пока цель в «Железной стойке», доля поглощённого бронёй урона
     * сразу возвращается в источник; строку об этом пишет {@link #logReflection}.
     *
     * @param source кто нанёс урон; null — статус (Ожог): отражать не в кого
     */
    @NotNull
    Damage deal(@NotNull Fighter target, double amount, @Nullable Fighter source) {
        if (amount <= 0) return Damage.NONE;

        double absorbed = target.takeHit(amount);
        double reflected = 0;
        if (absorbed > 0 && source != null && target.reflects(state.now())) {
            reflected = absorbed * target.ability().param(IronGuard.REFLECT, IronGuard.NO_REFLECT);
            source.loseHealth(reflected);
        }
        return new Damage(amount, absorbed, reflected);
    }

    /** Строка журнала об отражённом уроне — её место сразу после строки самого удара. */
    void logReflection(@NotNull Fighter owner, @NotNull Fighter attacker, @NotNull Damage damage) {
        if (damage.reflected() <= 0) return;

        journal.record(owner.side(), attacker.side(), Type.THORNS, damage.reflected(), 0, REFLECTION,
                CombatText.REFLECT, owner.ability().name() + ": " + fmt(damage.reflected())
                        + " урона отражено в " + attacker.name(), false);
    }
}
