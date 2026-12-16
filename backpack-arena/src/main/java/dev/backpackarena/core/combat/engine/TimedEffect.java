package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.model.EffectDef;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Эффект предмета или дара, который срабатывает по таймеру. */
final class TimedEffect {

    private final int itemIndex;
    private final String source;
    private final EffectDef effect;
    private final Cooldown cooldown = new Cooldown();

    TimedEffect(int itemIndex, @NotNull String source, @NotNull EffectDef effect) {
        this.itemIndex = itemIndex;
        this.source = Objects.requireNonNull(source, "source");
        this.effect = Objects.requireNonNull(effect, "effect");
    }

    int itemIndex() { return itemIndex; }

    @NotNull
    String source() {
        return source;
    }

    @NotNull
    EffectDef effect() {
        return effect;
    }

    /** Прибавляет время к таймеру; true — пора сработать. */
    boolean ready(double seconds) {
        return cooldown.advance(seconds, effect.interval());
    }
}
