package dev.backpackarena.core.model;

/** Шесть уровней редкости из ТЗ. Цвет — hex из дизайна экранов (Design: «Backpack Arena — экраны режима»). */
public enum Rarity {
    COMMON("Обычный", 0xD7DBE0),
    RARE("Редкий", 0x5AA9FF),
    EPIC("Эпический", 0xC07BFF),
    LEGENDARY("Легендарный", 0xFFB43A),
    MYTHIC("Мифический", 0xFF6B6B),
    UNIQUE("Уникальный", 0xFFE45C);

    private final String displayName;
    private final int color;

    Rarity(String displayName, int color) {
        this.displayName = displayName;
        this.color = color;
    }

    public String displayName() {
        return displayName;
    }

    public int color() {
        return color;
    }
}
