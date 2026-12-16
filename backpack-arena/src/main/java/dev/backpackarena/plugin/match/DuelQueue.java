package dev.backpackarena.plugin.match;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import org.jetbrains.annotations.NotNull;

/** Очередь дуэлей: игроки ждут соперника в порядке входа. */
public final class DuelQueue {

    private record Entry(HeroPick pick, Match.Mode mode) {
    }

    private final Map<UUID, Entry> waiting = new LinkedHashMap<>();

    /** Соперник, снятый с очереди. */
    public record Opponent(@NotNull UUID player, @NotNull HeroPick pick) {

        public Opponent {
            Objects.requireNonNull(player, "player");
            Objects.requireNonNull(pick, "pick");
        }
    }

    public boolean contains(@NotNull UUID player) {
        return waiting.containsKey(Objects.requireNonNull(player, "player"));
    }

    public void join(@NotNull UUID player, @NotNull HeroPick pick) {
        join(player, pick, Match.Mode.DUEL);
    }

    public void join(@NotNull UUID player, @NotNull HeroPick pick, @NotNull Match.Mode mode) {
        if (mode == Match.Mode.TRAINING) throw new IllegalArgumentException("У тренировки нет очереди");
        waiting.put(Objects.requireNonNull(player, "player"),
                new Entry(Objects.requireNonNull(pick, "pick"), Objects.requireNonNull(mode, "mode")));
    }

    /** @return true, если игрок был в очереди */
    public boolean leave(@NotNull UUID player) {
        return waiting.remove(Objects.requireNonNull(player, "player")) != null;
    }

    /**
     * Снимает с очереди первого соперника для {@code player} и самого игрока. Ждущие, которые сейчас не
     * могут играть ({@code canPlay} = false: вышли или уже в матче), убираются из очереди по пути.
     */
    @NotNull
    public Optional<Opponent> pollOpponent(@NotNull UUID player, @NotNull Predicate<UUID> canPlay) {
        return pollOpponent(player, Match.Mode.DUEL, canPlay);
    }

    @NotNull
    public Optional<Opponent> pollOpponent(@NotNull UUID player, @NotNull Match.Mode mode,
                                           @NotNull Predicate<UUID> canPlay) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(canPlay, "canPlay");

        Iterator<Map.Entry<UUID, Entry>> it = waiting.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Entry> next = it.next();
            if (next.getKey().equals(player) || next.getValue().mode() != mode) continue;

            it.remove();
            if (canPlay.test(next.getKey())) {
                waiting.remove(player);
                return Optional.of(new Opponent(next.getKey(), next.getValue().pick()));
            }
        }
        return Optional.empty();
    }

    public void clear() {
        waiting.clear();
    }
}
