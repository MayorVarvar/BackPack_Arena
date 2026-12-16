package dev.backpackarena.plugin.match;

import java.util.Objects;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;

/** Идентификатор матча — ключ записи в истории матчей. */
public record MatchId(@NotNull UUID value) {

    public MatchId {
        Objects.requireNonNull(value, "value");
    }

    @NotNull
    public static MatchId random() {
        return new MatchId(UUID.randomUUID());
    }
}
