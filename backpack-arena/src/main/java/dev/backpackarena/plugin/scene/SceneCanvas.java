package dev.backpackarena.plugin.scene;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.NotNull;

/** Куда декорации кладут блоки: запоминает занятые места, чтобы свет не заменил реквизит. */
final class SceneCanvas {

    private static final int COORDINATE_MASK = 0xFFFF;

    private final SceneSet.Sink sink;
    private final Set<Long> used = new HashSet<>();

    SceneCanvas(@NotNull SceneSet.Sink sink) {
        this.sink = Objects.requireNonNull(sink, "sink");
    }

    void put(int x, int y, int z, @NotNull String block) {
        used.add(key(x, y, z));
        sink.set(x, y, z, block);
    }

    boolean isUsed(int x, int y, int z) {
        return used.contains(key(x, y, z));
    }

    /** Детерминированный шум: одна и та же сцена при каждой постройке. */
    static int hash(int x, int z) {
        int h = x * 73856093 ^ z * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & COORDINATE_MASK) << 32) | ((long) (y & COORDINATE_MASK) << 16) | (z & COORDINATE_MASK);
    }
}
