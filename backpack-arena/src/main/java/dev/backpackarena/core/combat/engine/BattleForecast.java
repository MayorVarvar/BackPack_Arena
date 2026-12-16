package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.combat.FighterSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Прогон той же сборки против неподвижной цели. Случайные эффекты получают свой seed. */
public final class BattleForecast {
    public static final int HORIZON = 10;
    public record Activation(int index, double time, double missing) {}
    private final List<Activation> events = new ArrayList<>();
    private final List<Double> levels = new ArrayList<>();
    private double capacity;

    BattleForecast() {}

    public static BattleForecast calculate(FighterSpec player, CombatConfig config) {
        FighterSpec dummy = new FighterSpec("Манекен", player.hero(), List.of(), List.of(),
                Map.of("max-hp", 1000000.0), List.of());
        return new Battle(player, dummy, config, 731).preview();
    }

    void sample(Fighter player) {
        capacity = player.stats().maxStamina();
        levels.add(player.stamina());
    }

    void note(int index, double time, double missing) {
        if (index >= 0 && time <= HORIZON + 1e-8) events.add(new Activation(index, time, Math.max(0, missing)));
    }

    public double capacity() { return capacity; }
    public List<Activation> events() { return List.copyOf(events); }
    public List<Double> levels() { return List.copyOf(levels); }
}
