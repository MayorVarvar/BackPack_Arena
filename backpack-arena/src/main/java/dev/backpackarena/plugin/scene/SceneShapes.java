package dev.backpackarena.plugin.scene;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Реквизит из нескольких блоков: фонарный столб, деревья, прилавок, чучело, улей, валун, друза. */
final class SceneShapes {

    private final SceneCanvas canvas;
    private final SceneTheme theme;

    SceneShapes(@NotNull SceneCanvas canvas, @NotNull SceneTheme theme) {
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    void lampPost(int x, int z, String post, int height) {
        for (int y = 0; y < height; y++) {
            canvas.put(x, y, z, post);
        }
        canvas.put(x, height, z, theme.lamp());
    }

    /** Дерево: ствол и шапка листвы радиусом 2 с рваными углами. */
    void tree(int x, int z, String log, String leaves, int height) {
        int top = height - 1;
        for (int dy = -2; dy <= 1; dy++) {
            int r = dy >= 0 ? 1 : 2;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    boolean corner = Math.abs(dx) == r && Math.abs(dz) == r;
                    if (corner && (r == 1 && dy == 1 || SceneCanvas.hash(Math.abs(x) + dx * dx, z + dz + dy) % 2 == 0)) {
                        continue;
                    }
                    canvas.put(x + dx, top + dy, z + dz, leaves);
                }
            }
        }
        for (int y = 0; y < height; y++) {
            canvas.put(x, y, z, log);
        }
    }

    /** Ель: конус из ярусов хвои. */
    void spruce(int x, int z, int height) {
        for (int y = 2; y <= height; y++) {
            int d = height - y;
            int r = d >= 4 ? 2 - (d & 1) : d >= 1 ? 1 : 0;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (r == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                    canvas.put(x + dx, y, z + dz, "spruce_leaves[persistent=true]");
                }
            }
        }
        for (int y = 0; y < height; y++) {
            canvas.put(x, y, z, "spruce_log");
        }
    }

    /** Торговый прилавок 3 × 2: столбы, полосатый навес, товар на прилавке. */
    void stall(int x, int z, String a, String b, String goods) {
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dz = -1; dz <= 0; dz++) {
                for (int y = 0; y < 3; y++) {
                    canvas.put(x + dx, y, z + dz, "spruce_fence");
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                canvas.put(x + dx, 3, z + dz, (dx & 1) == 0 ? a : b);
            }
        }
        canvas.put(x, 0, z, "spruce_planks");
        canvas.put(x, 1, z, goods);
        canvas.put(x, 0, z - 1, "barrel[facing=up]");
    }

    /** Чучело: столб, тюк сена, тыквенная голова. */
    void dummy(int x, int z) {
        canvas.put(x, 0, z, "spruce_fence");
        canvas.put(x, 1, z, "hay_block");
        canvas.put(x, 2, z, "carved_pumpkin[facing=south]");
    }

    /** Улей на столбике. */
    void hive(int x, int z, String hive) {
        canvas.put(x, 0, z, "birch_fence");
        canvas.put(x, 1, z, hive);
    }

    /** Замшелый валун. */
    void boulder(int x, int z) {
        canvas.put(x, 0, z, "mossy_cobblestone");
        canvas.put(x + Integer.signum(x), 0, z, "cobblestone");
        canvas.put(x, 0, z - 1, "mossy_cobblestone");
        canvas.put(x, 1, z, "moss_block");
    }

    /** Аметистовая друза: столб из блоков и кристаллы вокруг. */
    void crystal(int x, int z) {
        for (int y = 0; y < 3; y++) {
            canvas.put(x, y, z, "amethyst_block");
        }
        canvas.put(x, 3, z, "amethyst_cluster[facing=up]");
        canvas.put(x + 1, 0, z, "amethyst_block");
        canvas.put(x - 1, 0, z, "amethyst_block");
        canvas.put(x + 1, 1, z, "amethyst_cluster[facing=up]");
        canvas.put(x - 1, 1, z, "amethyst_cluster[facing=up]");
        canvas.put(x, 0, z + 1, "large_amethyst_bud[facing=up]");
    }
}
