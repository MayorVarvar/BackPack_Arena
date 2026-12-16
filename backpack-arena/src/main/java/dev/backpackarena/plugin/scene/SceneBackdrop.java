package dev.backpackarena.plugin.scene;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Пол с кругом арены и стена-задник в стиле арены. Сцена симметрична: блок x отражается в −x. */
final class SceneBackdrop {

    private final SceneCanvas canvas;
    private final SceneTheme theme;

    SceneBackdrop(@NotNull SceneCanvas canvas, @NotNull SceneTheme theme) {
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    void floor() {
        for (int x = SceneSet.FLOOR_MIN_X; x <= SceneSet.FLOOR_MAX_X; x++) {
            for (int z = SceneSet.FLOOR_MIN_Z; z <= SceneSet.FLOOR_MAX_Z; z++) {
                double d = Math.sqrt(x * x + z * z);
                String b;
                if (d <= 4.6) {
                    b = theme.ring();
                } else if (d <= 5.6) {
                    b = theme.rim();
                } else {
                    int h = SceneCanvas.hash(x, z);
                    b = h % 13 == 0 ? theme.floorDot() : h % 4 == 0 ? theme.floorAlt() : theme.floor();
                }
                canvas.put(x, -1, z, b);
            }
        }
    }

    void wall() {
        switch (theme.style()) {
            case PALISADE -> palisade();
            case FACADE -> facade();
            case SHELVES -> shelves();
            case HEDGE -> hedge();
            case STONE -> stone();
        }
    }

    /** Частокол тренировочной площадки: брёвна разной высоты и две поперечные балки. */
    private void palisade() {
        for (int x = -28; x <= 28; x++) {
            int h = 6 + SceneCanvas.hash(Math.abs(x), 3) % 3;
            for (int y = 0; y < h; y++) {
                canvas.put(x, y, -14, (x & 1) == 0 ? theme.wall() : theme.wallAlt());
            }
            canvas.put(x, h, -14, theme.trim());
            canvas.put(x, 1, -13, "stripped_spruce_log[axis=x]");
            canvas.put(x, 4, -13, "stripped_spruce_log[axis=x]");
        }
    }

    /** Фасады домов рынка: побелка, тёмные балки, окна, полосатые навесы. Дом посередине — за героями. */
    private void facade() {
        for (int x = -28; x <= 28; x++) {
            int seg = Math.floorMod(x - 5, 10);
            int house = (int) ((Math.abs(x - 0.5) + 4.5) / 10);
            int h = house % 2 == 0 ? 9 : 8;
            for (int y = 0; y < h; y++) {
                boolean beam = seg == 0 || y == 0 || y == 4 || y == h - 1;
                boolean window = !beam && (seg == 2 || seg == 3 || seg == 7 || seg == 8) && (y == 2 || y == 6);
                boolean door = seg == 5 && y >= 1 && y <= 2;
                canvas.put(x, y, -14, door ? "spruce_planks" : beam ? theme.wallAlt() : window ? "light_blue_stained_glass"
                        : theme.wall());
            }
            canvas.put(x, h, -14, theme.trim());
            canvas.put(x, h, -13, theme.trim());
            canvas.put(x, h + 1, -15, theme.trim());
            if (seg != 0) {
                canvas.put(x, 3, -13, (x & 1) == 0 ? SceneTheme.AWNINGS[house % SceneTheme.AWNINGS.length] : "white_wool");
            }
        }
    }

    /** Стена лавки волшебника: книжные полки в тёмных рамах и круглый витраж за героями. */
    private void shelves() {
        for (int x = -28; x <= 28; x++) {
            boolean frame = Math.floorMod(x - 5, 10) == 0;
            for (int y = 0; y <= SceneTheme.WALL_HEIGHT; y++) {
                int dy = y - 5;
                int r2 = x * x + dy * dy;
                String b;
                if (r2 <= 9 && !frame) {
                    b = ((x + y) & 1) == 0 ? "purple_stained_glass" : "magenta_stained_glass";
                } else if (r2 <= 16 && !frame) {
                    b = "amethyst_block";
                } else if (frame) {
                    b = theme.pillar();
                } else {
                    b = y == 0 || y == 4 || y == SceneTheme.WALL_HEIGHT ? theme.wallAlt() : theme.wall();
                }
                canvas.put(x, y, -14, b);
            }
            canvas.put(x, SceneTheme.WALL_HEIGHT + 1, -14, theme.trim());
        }
    }

    /** Живая изгородь в три слоя: передний ниже, верх неровный. */
    private void hedge() {
        for (int x = -28; x <= 28; x++) {
            int h = 7 + SceneCanvas.hash(Math.abs(x), 7) % 3;
            for (int layer = 0; layer < 3; layer++) {
                int z = -14 - layer;
                for (int y = 0; y < h - 2 + layer; y++) {
                    canvas.put(x, y, z, SceneCanvas.hash(x * 3 + layer, y) % 5 == 0 ? theme.wallAlt() : theme.wall());
                }
            }
        }
    }

    /** Стена кузницы: кладка с поясами и опорами, горны в стене, трубы с дымом. */
    private void stone() {
        for (int x = -28; x <= 28; x++) {
            boolean pier = Math.floorMod(x - 5, 10) == 0;
            for (int y = 0; y < SceneTheme.WALL_HEIGHT; y++) {
                canvas.put(x, y, -14, pier ? theme.pillar() : y % 4 == 3 ? theme.wallAlt() : theme.wall());
            }
            canvas.put(x, SceneTheme.WALL_HEIGHT, -14, theme.trim());
            if (!pier && (x & 1) == 0) {
                canvas.put(x, SceneTheme.WALL_HEIGHT + 1, -14, theme.trim());
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            canvas.put(10 * s, 0, -14, "blast_furnace[facing=south,lit=true]");
            canvas.put(10 * s, 1, -14, "blast_furnace[facing=south,lit=true]");
            for (int dx = 0; dx <= 1; dx++) {
                int x = s * (18 + dx);
                for (int y = SceneTheme.WALL_HEIGHT; y < SceneTheme.WALL_HEIGHT + 4; y++) {
                    canvas.put(x, y, -15, "bricks");
                }
                canvas.put(x, SceneTheme.WALL_HEIGHT + 4, -15, "campfire[lit=true,signal_fire=true]");
            }
        }
    }
}
