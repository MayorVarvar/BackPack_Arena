package dev.backpackarena.plugin.scene;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** Реквизит арены: колонны перед стеной, предметы по бокам и мелочь на полу — по теме арены. */
final class SceneProps {

    private static final String APIARY = "apiary";
    private static final String[] FLOWERS = {"dandelion", "poppy", "cornflower", "oxeye_daisy", "allium",
            "azure_bluet", "pink_tulip", "lily_of_the_valley"};

    private final String id;
    private final SceneCanvas canvas;
    private final SceneTheme theme;
    private final SceneShapes shapes;

    SceneProps(@NotNull String id, @NotNull SceneCanvas canvas, @NotNull SceneTheme theme) {
        this.id = Objects.requireNonNull(id, "id");
        this.canvas = Objects.requireNonNull(canvas, "canvas");
        this.theme = Objects.requireNonNull(theme, "theme");
        this.shapes = new SceneShapes(canvas, theme);
    }

    /** Колонны, фонари или деревья перед стеной на x = ±8, ±16, ±24. */
    void pillars() {
        for (int s = -1; s <= 1; s += 2) {
            for (int k = 1; k <= 3; k++) {
                int x = s * 8 * k;
                switch (theme.style()) {
                    case PALISADE, FACADE -> shapes.lampPost(x, -12, theme.pillar(), 3);
                    case SHELVES -> {
                        for (int y = 0; y < SceneTheme.WALL_HEIGHT; y++) {
                            canvas.put(x, y, -13, theme.pillar());
                        }
                        canvas.put(x, SceneTheme.WALL_HEIGHT, -13, theme.lamp());
                    }
                    case HEDGE -> {
                        boolean birch = APIARY.equals(id);
                        shapes.tree(x, -12, birch ? "birch_log" : k == 2 ? "spruce_log" : "dark_oak_log",
                                birch ? "birch_leaves[persistent=true]" : k == 2 ? "spruce_leaves[persistent=true]"
                                        : "dark_oak_leaves[persistent=true]", 9 + k % 2);
                    }
                    case STONE -> {
                        canvas.put(x, 0, -11, "stone_bricks");
                        canvas.put(x, 1, -11, "campfire[lit=true]");
                    }
                }
            }
        }
    }

    /** Реквизит одной стороны: s = 1 — справа, −1 — слева (зеркально). */
    void props(int s) {
        switch (id) {
            case "market" -> {
                canvas.put(s * 8, 0, -2, "barrel[facing=up]");
                canvas.put(s * 9, 0, -2, "barrel[facing=up]");
                canvas.put(s * 8, 1, -2, "pumpkin");
                shapes.stall(s * 10, -4, SceneTheme.AWNINGS[0], "white_wool", "melon");
                shapes.stall(s * 15, -8, SceneTheme.AWNINGS[2], "white_wool", "pumpkin");
                canvas.put(s * 19, 0, -11, "hay_block");
                canvas.put(s * 20, 0, -11, "hay_block");
                canvas.put(s * 19, 1, -11, "hay_block");
                canvas.put(s * 12, 0, -11, "composter");
                shapes.lampPost(s * 7, -7, "dark_oak_fence", 3);
            }
            case "wizard_shop" -> {
                canvas.put(s * 8, 0, -2, "water_cauldron[level=3]");
                canvas.put(s * 9, 0, -2, "brewing_stand");
                canvas.put(s * 10, 0, -4, "enchanting_table");
                canvas.put(s * 9, 0, -5, "bookshelf");
                canvas.put(s * 11, 0, -5, "bookshelf");
                canvas.put(s * 9, 1, -5, "purple_candle[candles=3,lit=true]");
                canvas.put(s * 11, 1, -5, "purple_candle[candles=2,lit=true]");
                for (int dx = -1; dx <= 1; dx++) {
                    for (int y = 0; y < 3; y++) {
                        canvas.put(s * (14 + dx), y, -8, "bookshelf");
                    }
                    canvas.put(s * (14 + dx), 3, -8, "amethyst_cluster[facing=up]");
                }
                shapes.crystal(s * 18, -10);
                canvas.put(s * 9, 0, -10, "lectern[facing=south]");
            }
            case "apiary" -> {
                shapes.hive(s * 8, -2, "beehive[facing=south]");
                shapes.hive(s * 10, -4, "bee_nest[facing=south]");
                canvas.put(s * 9, 0, -1, "hay_block");
                canvas.put(s * 12, 0, -6, "honey_block");
                canvas.put(s * 13, 0, -6, "honeycomb_block");
                shapes.tree(s * 14, -9, "birch_log", "birch_leaves[persistent=true]", 6);
                for (int dx = 0; dx < 3; dx++) {
                    canvas.put(s * (18 + dx), 0, -11, "beehive[facing=south]");
                }
                canvas.put(s * 19, 1, -11, "bee_nest[facing=south]");
            }
            case "forest" -> {
                shapes.boulder(s * 8, -1);
                canvas.put(s * 9, 0, -3, "red_mushroom");
                canvas.put(s * 10, 0, -3, "brown_mushroom");
                canvas.put(s * 10, 0, -2, "sweet_berry_bush[age=3]");
                shapes.tree(s * 12, -6, "oak_log", "oak_leaves[persistent=true]", 6);
                shapes.spruce(s * 17, -9, 8);
                shapes.boulder(s * 20, -5);
                canvas.put(s * 21, 0, -11, "sweet_berry_bush[age=3]");
            }
            case "forge" -> {
                canvas.put(s * 8, 0, -2, "anvil[facing=east]");
                canvas.put(s * 9, 0, -3, "lava_cauldron");
                canvas.put(s * 10, 0, -3, "grindstone[face=floor,facing=south]");
                canvas.put(s * 12, 0, -7, "smithing_table");
                canvas.put(s * 13, 0, -7, "blast_furnace[facing=south,lit=true]");
                canvas.put(s * 14, 0, -7, "lava_cauldron");
                for (int dx = 0; dx < 3; dx++) {
                    canvas.put(s * (17 + dx), 0, -10, "coal_block");
                }
                canvas.put(s * 18, 1, -10, "coal_block");
                canvas.put(s * 17, 1, -10, "iron_block");
                canvas.put(s * 21, 0, -6, "barrel[facing=up]");
                canvas.put(s * 21, 1, -6, "barrel[facing=up]");
            }
            default -> {
                canvas.put(s * 8, 0, -2, "hay_block");
                canvas.put(s * 9, 0, -2, "hay_block");
                canvas.put(s * 8, 1, -2, "hay_block");
                shapes.dummy(s * 9, -3);
                shapes.dummy(s * 12, -6);
                shapes.tree(s * 16, -9, "oak_log", "oak_leaves[persistent=true]", 6);
                shapes.spruce(s * 21, -11, 8);
                canvas.put(s * 11, 0, -11, "barrel[facing=up]");
                canvas.put(s * 12, 0, -11, "barrel[facing=up]");
                canvas.put(s * 11, 1, -11, "barrel[facing=up]");
                canvas.put(s * 6, 0, -9, "target");
            }
        }
    }

    /** Мелочь на полу вне круга арены: трава, цветы, грибы, свечи — по теме. */
    void scatter() {
        for (int x = -27; x <= 27; x++) {
            for (int z = -12; z <= 9; z++) {
                if (x * x + z * z <= 42 || (Math.abs(x) <= 2 && z >= 4)) continue;
                int h = SceneCanvas.hash(x * 7 + 1, z * 5 + 2);
                String b = switch (id) {
                    case "apiary" -> h % 4 == 0 ? FLOWERS[h / 4 % FLOWERS.length] : h % 7 == 0 ? "short_grass" : null;
                    case "forest" -> h % 4 == 0 ? (h / 4 % 3 == 0 ? "fern" : "short_grass")
                            : h % 29 == 0 ? "brown_mushroom" : null;
                    case "wizard_shop" -> h % 23 == 0 ? "candle[candles=" + (1 + h / 23 % 4) + ",lit=true]" : null;
                    case "market", "forge" -> null;
                    default -> h % 6 == 0 ? "short_grass" : null;
                };
                if (b != null) {
                    canvas.put(x, 0, z, b);
                }
            }
        }
    }
}
