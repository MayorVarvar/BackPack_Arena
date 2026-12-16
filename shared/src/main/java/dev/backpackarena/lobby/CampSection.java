package dev.backpackarena.lobby;

/** Семейство экранов лагеря. Глиф задаёт расположение кнопок, семейство — панораму комнаты. */
public enum CampSection {
    HEROES, PROFILE, ARENAS, BUILDS, MARKET, COLLECTIONS, RECIPES, UPGRADES;

    public static final String FONT = "camp_sections";
    public static final int PANEL_HEIGHT = 132;

    public static CampSection forGlyph(char glyph) {
        if (glyph >= 0xE010 && glyph <= 0xE017) return HEROES;
        return switch (glyph) {
            case 0xE002 -> HEROES;
            case 0xE006, 0xE01A, 0xE01E, 0xE01F, 0xE023, 0xE026, 0xE027 -> PROFILE;
            case 0xE00C, 0xE019, 0xE01D, 0xE022, 0xE02C -> ARENAS;
            case 0xE00B, 0xE018, 0xE02B -> BUILDS;
            case 0xE007, 0xE00D, 0xE00E, 0xE00F, 0xE020, 0xE021 -> COLLECTIONS;
            case 0xE00A -> RECIPES;
            case 0xE008, 0xE02A, 0xE02E -> UPGRADES;
            case 0xE01C, 0xE029, 0xE02D -> MARKET;
            default -> null;
        };
    }
}
