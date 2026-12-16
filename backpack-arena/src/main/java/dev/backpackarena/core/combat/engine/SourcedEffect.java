package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.model.EffectDef;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Эффект вместе с именем предмета или дара, который его даёт. */
record SourcedEffect(int itemIndex, @NotNull String source, @NotNull EffectDef effect) {

    SourcedEffect {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(effect, "effect");
    }
}
