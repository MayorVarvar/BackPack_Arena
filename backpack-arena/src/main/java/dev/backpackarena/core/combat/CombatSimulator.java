package dev.backpackarena.core.combat;

import dev.backpackarena.core.combat.engine.Battle;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Серверный детерминированный автобой. Одинаковые входы и seed дают одинаковый результат,
 * поэтому бой можно пересчитать для проверки или повтора.
 *
 * <p>Журнал ({@link CombatEvent}): у каждого события — кто действовал, на кого, сколько урона
 * ушло в броню, пометка о дополнительных эффектах и состояние обеих сторон после события.
 * Эффекты начала боя сводятся в одну строку START, эффекты удара — в пометку строки удара;
 * сами они остаются в журнале «тихими» событиями (для итогов, всплывающих чисел и книги журнала).
 */
public final class CombatSimulator {

    private CombatSimulator() {
    }

    @NotNull
    public static CombatResult simulate(@NotNull FighterSpec left, @NotNull FighterSpec right,
                                        @NotNull CombatConfig config, long seed) {
        Objects.requireNonNull(left, "left");
        Objects.requireNonNull(right, "right");
        Objects.requireNonNull(config, "config");
        return new Battle(left, right, config, seed).run();
    }
}
