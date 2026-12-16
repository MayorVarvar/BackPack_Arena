package dev.backpackarena.plugin.scene;

import org.jetbrains.annotations.NotNull;

/** Блоки арены: пол, круг арены, стена-задник, колонны и фонари. Вид стены задаёт {@link Style}. */
record SceneTheme(@NotNull Style style, @NotNull String floor, @NotNull String floorAlt, @NotNull String floorDot,
                  @NotNull String ring, @NotNull String rim, @NotNull String wall, @NotNull String wallAlt,
                  @NotNull String trim, @NotNull String pillar, @NotNull String lamp) {

    static final int WALL_HEIGHT = 8;
    static final String[] AWNINGS = {"red_wool", "yellow_wool", "light_blue_wool", "lime_wool"};

    enum Style { PALISADE, FACADE, SHELVES, HEDGE, STONE }

    /** Тема арены по её id из arenas.yml; неизвестная арена выглядит как тренировочная площадка. */
    @NotNull
    static SceneTheme of(@NotNull String id) {
        return switch (id) {
            case "market" -> new SceneTheme(Style.FACADE, "polished_andesite", "andesite", "mossy_cobblestone",
                    "smooth_sandstone", "bricks", "white_terracotta", "stripped_dark_oak_log", "dark_oak_planks",
                    "dark_oak_fence", "lantern");
            case "wizard_shop" -> new SceneTheme(Style.SHELVES, "deepslate_tiles", "polished_deepslate",
                    "cracked_deepslate_tiles", "purpur_block", "amethyst_block", "bookshelf", "dark_oak_planks",
                    "dark_oak_planks", "dark_oak_log", "soul_lantern");
            case "apiary" -> new SceneTheme(Style.HEDGE, "grass_block", "moss_block", "rooted_dirt", "honeycomb_block",
                    "birch_planks", "oak_leaves[persistent=true]", "flowering_azalea_leaves[persistent=true]",
                    "birch_planks", "birch_log", "lantern");
            case "forest" -> new SceneTheme(Style.HEDGE, "moss_block", "grass_block", "podzol", "coarse_dirt",
                    "mossy_cobblestone", "dark_oak_leaves[persistent=true]", "oak_leaves[persistent=true]",
                    "dark_oak_leaves[persistent=true]", "dark_oak_log", "shroomlight");
            case "forge" -> new SceneTheme(Style.STONE, "stone_bricks", "cracked_stone_bricks", "polished_blackstone",
                    "polished_blackstone_bricks", "magma_block", "deepslate_bricks", "polished_blackstone_bricks",
                    "chiseled_deepslate", "polished_basalt", "lantern");
            default -> new SceneTheme(Style.PALISADE, "grass_block", "coarse_dirt", "rooted_dirt", "dirt_path",
                    "oak_planks", "spruce_log", "stripped_spruce_log", "spruce_fence", "spruce_fence", "lantern");
        };
    }
}
