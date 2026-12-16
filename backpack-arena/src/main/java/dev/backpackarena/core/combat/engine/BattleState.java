package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.combat.FighterSpec;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import org.jetbrains.annotations.NotNull;

/** Состояние боя: обе стороны, время и случайность. Одинаковый seed — одинаковый бой. */
final class BattleState {

    static final int LEFT = 0;
    static final int RIGHT = 1;

    private final CombatConfig config;
    private final Random random;
    private final List<Fighter> fighters;
    private double now;

    BattleState(@NotNull FighterSpec left, @NotNull FighterSpec right, @NotNull CombatConfig config, long seed) {
        this.config = Objects.requireNonNull(config, "config");
        this.random = new Random(seed);
        this.fighters = List.of(new Fighter(LEFT, left, config), new Fighter(RIGHT, right, config));
    }

    @NotNull
    CombatConfig config() {
        return config;
    }

    /** Следующее случайное число боя, от 0 до 1. Порядок бросков — часть правил: от него зависит повтор боя. */
    double roll() {
        return random.nextDouble();
    }

    /** Время боя, секунды. */
    double now() {
        return now;
    }

    void setNow(double now) {
        this.now = now;
    }

    @NotNull
    List<Fighter> fighters() {
        return fighters;
    }

    @NotNull
    Fighter fighter(int side) {
        return fighters.get(side);
    }

    @NotNull
    Fighter enemyOf(@NotNull Fighter fighter) {
        return fighters.get(1 - fighter.side());
    }

    boolean bothAlive() {
        return fighters.get(LEFT).alive() && fighters.get(RIGHT).alive();
    }
}
