package dev.backpackarena.plugin.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Раскладка экрана боя: камере ничего не мешает, герои стоят на круге, игрок ходит по полу и не упадёт с края. */
class SceneSetTest {

    private static final List<String> ARENAS = List.of("training", "market", "wizard_shop", "apiary", "forest",
            "forge", "нет такой");
    private static final double EYE_X = SceneSet.SPAWN_X;
    private static final double EYE_Y = SceneSet.CAMERA_Y;
    private static final double EYE_Z = SceneSet.SPAWN_Z;

    private static Map<Long, String> layout(String arena) {
        Map<Long, String> blocks = new HashMap<>();
        SceneSet.layout(arena, (x, y, z, b) -> {
            assertTrue(x >= SceneSet.MIN_X && x <= SceneSet.MAX_X && y >= SceneSet.MIN_Y && y <= SceneSet.MAX_Y
                    && z >= SceneSet.MIN_Z && z <= SceneSet.MAX_Z, arena + ": блок вне области " + x + " " + y + " " + z);
            blocks.put(key(x, y, z), b);
        });
        return blocks;
    }

    @Test
    void cameraSeesBothHeroes() {
        for (String arena : ARENAS) {
            Map<Long, String> blocks = layout(arena);
            for (int side = -1; side <= 1; side += 2) {
                double hx = SceneSet.CENTER_X + 2 * side;
                for (double hy = 0.2; hy <= 3.7; hy += 0.5) {
                    for (double dx = -0.5; dx <= 0.5; dx += 0.25) {
                        String hit = cast(blocks, hx + dx - EYE_X, hy - EYE_Y, SceneSet.CENTER_Z - EYE_Z, 1);
                        assertNull(hit, arena + ": герой закрыт блоком " + hit);
                    }
                }
            }
        }
    }

    /** Ниже горизонта камера при FOV 70 всегда упирается в пол или задник, а не в пустоту. */
    @Test
    void noVoidBelowHorizon() {
        double pitch = Math.toRadians(SceneSet.CAMERA_PITCH);
        double tanV = Math.tan(Math.toRadians(35));
        double tanH = tanV * 16 / 9;
        double[] f = {0, -Math.sin(pitch), -Math.cos(pitch)};
        double[] r = {1, 0, 0};
        double[] u = {0, Math.cos(pitch), -Math.sin(pitch)};
        for (String arena : ARENAS) {
            Map<Long, String> blocks = layout(arena);
            for (double nx = -1; nx <= 1.001; nx += 0.1) {
                for (double ny = -1; ny <= 0.25; ny += 0.05) {
                    double[] d = new double[3];
                    for (int i = 0; i < 3; i++) {
                        d[i] = f[i] + r[i] * nx * tanH + u[i] * ny * tanV;
                    }
                    double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                    String hit = cast(blocks, d[0] / len * 60, d[1] / len * 60, d[2] / len * 60, 1);
                    if (hit == null) {
                        fail(arena + ": в кадре пустота (" + nx + ", " + ny + ")");
                    }
                }
            }
        }
    }

    @Test
    void heroesStandOnTheRing() {
        for (String arena : ARENAS) {
            Map<Long, String> blocks = layout(arena);
            String ring = blocks.get(key(0, -1, 0));
            assertEquals(ring, blocks.get(key(-2, -1, 0)), arena);
            assertEquals(ring, blocks.get(key(2, -1, 0)), arena);
            for (int x = -3; x <= 3; x++) {
                for (int y = 0; y <= 4; y++) {
                    for (int z = -1; z <= 1; z++) {
                        assertNull(blocks.get(key(x, y, z)), arena + ": на арене блок " + x + " " + y + " " + z);
                    }
                }
            }
        }
    }

    @Test
    void playerSpawnsOnTheFloorInFreeSpace() {
        int x = (int) Math.floor(SceneSet.SPAWN_X);
        int y = (int) Math.floor(SceneSet.SPAWN_Y);
        int z = (int) Math.floor(SceneSet.SPAWN_Z);
        for (String arena : ARENAS) {
            Map<Long, String> blocks = layout(arena);
            String floor = blocks.get(key(x, y - 1, z));
            assertTrue(floor != null && !invisible(floor), arena + ": под точкой появления нет пола");
            for (int dy = 0; dy <= 1; dy++) {
                String b = blocks.get(key(x, y + dy, z));
                assertTrue(b == null || b.startsWith("light["), arena + ": точку появления занимает " + b);
            }
        }
    }

    @Test
    void noBarriersOnTheFloor() {
        for (String arena : ARENAS) {
            Map<Long, String> blocks = layout(arena);
            for (int x = SceneSet.FLOOR_MIN_X; x <= SceneSet.FLOOR_MAX_X; x++) {
                for (int z = SceneSet.FLOOR_MIN_Z; z <= SceneSet.FLOOR_MAX_Z; z++) {
                    for (int y = 0; y <= SceneSet.MAX_Y; y++) {
                        assertTrue(!"barrier".equals(blocks.get(key(x, y, z))), arena + ": барьер на полу " + x + " " + y + " " + z);
                    }
                }
            }
        }
    }

    @Test
    void invisibleWallSurroundsTheFloor() {
        for (String arena : ARENAS) {
            Map<Long, String> blocks = layout(arena);
            for (int y = 0; y <= SceneSet.MAX_Y; y++) {
                for (int x = SceneSet.FLOOR_MIN_X - 1; x <= SceneSet.FLOOR_MAX_X + 1; x++) {
                    assertEquals("barrier", blocks.get(key(x, y, SceneSet.FLOOR_MIN_Z - 1)), arena + " сзади " + x + " " + y);
                    assertEquals("barrier", blocks.get(key(x, y, SceneSet.FLOOR_MAX_Z + 1)), arena + " спереди " + x + " " + y);
                }
                for (int z = SceneSet.FLOOR_MIN_Z; z <= SceneSet.FLOOR_MAX_Z; z++) {
                    assertEquals("barrier", blocks.get(key(SceneSet.FLOOR_MIN_X - 1, y, z)), arena + " слева " + z + " " + y);
                    assertEquals("barrier", blocks.get(key(SceneSet.FLOOR_MAX_X + 1, y, z)), arena + " справа " + z + " " + y);
                }
            }
        }
    }

    @Test
    void walkableOnlyAboveTheFloor() {
        assertTrue(SceneSet.walkable(SceneSet.SPAWN_X, SceneSet.SPAWN_Y, SceneSet.SPAWN_Z));
        assertTrue(SceneSet.walkable(SceneSet.FLOOR_MAX_X + 0.99, 0, SceneSet.FLOOR_MIN_Z));
        assertTrue(!SceneSet.walkable(SceneSet.FLOOR_MAX_X + 1.01, 0, 0), "за правым краем");
        assertTrue(!SceneSet.walkable(SceneSet.FLOOR_MIN_X - 0.01, 0, 0), "за левым краем");
        assertTrue(!SceneSet.walkable(0, 0, SceneSet.FLOOR_MAX_Z + 1.01), "за передним краем");
        assertTrue(!SceneSet.walkable(0, 0, SceneSet.FLOOR_MIN_Z - 0.01), "за задним краем");
        assertTrue(!SceneSet.walkable(0, SceneSet.MIN_Y - 0.5, 0), "ниже пола");
    }

    private static boolean invisible(String block) {
        return block.equals("barrier") || block.startsWith("light[");
    }

    /**
     * Первый видимый блок на отрезке от глаза камеры (длина — {@code fraction} вектора) или null.
     * Барьеры и свет невидимы и не мешают.
     */
    private static String cast(Map<Long, String> blocks, double vx, double vy, double vz, double fraction) {
        double len = Math.sqrt(vx * vx + vy * vy + vz * vz) * fraction;
        for (double t = 0; t < len; t += 0.02) {
            double k = t / len * fraction;
            String b = blocks.get(key((int) Math.floor(EYE_X + vx * k), (int) Math.floor(EYE_Y + vy * k),
                    (int) Math.floor(EYE_Z + vz * k)));
            if (b != null && !invisible(b)) return b;
        }
        return null;
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0xFFFF) << 32) | ((long) (y & 0xFFFF) << 16) | (z & 0xFFFF);
    }
}
