package dev.backpackarena.plugin.match;

import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.progression.Loadout;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Выбор игрока перед матчем: герой, прогресс вне матча и арена (стиль экрана боя). */
public record HeroPick(@NotNull HeroDef hero, @NotNull Loadout loadout, @NotNull String arena) {

    public HeroPick {
        Objects.requireNonNull(hero, "hero");
        Objects.requireNonNull(loadout, "loadout");
        Objects.requireNonNull(arena, "arena");
    }
}
