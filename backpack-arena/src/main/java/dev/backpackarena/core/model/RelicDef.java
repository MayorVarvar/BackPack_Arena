package dev.backpackarena.core.model;

import java.util.Map;

/**
 * Реликвия — пассивный модификатор героя на весь матч.
 * Ключи модификаторов — {@link Modifiers#KEYS}. {@code hero} — id героя или null (артефакт для всех).
 */
public record RelicDef(String id, String name, String description, String material, Rarity rarity,
                       String hero, Map<String, Double> modifiers) {

    /** Артефакт героя выпадает только ему, без героя — всем. */
    public boolean availableFor(String heroId) {
        return hero == null || hero.equals(heroId);
    }

    /**
     * Артефакт уровня {@code level}: положительные бонусы × (1 + bonusPerLevel × (level − 1)).
     * Уровень 1 — сам артефакт.
     */
    public RelicDef atLevel(int level, double bonusPerLevel) {
        if (level <= 1 || bonusPerLevel <= 0) return this;
        double k = 1 + bonusPerLevel * (level - 1);
        Map<String, Double> scaled = new java.util.LinkedHashMap<>();
        modifiers.forEach((key, v) -> scaled.put(key, v > 0 ? Math.round(v * k * 1000) / 1000.0 : v));
        return new RelicDef(id, name, description, material, rarity, hero, java.util.Collections.unmodifiableMap(scaled));
    }

    public double mod(String key) {
        Double v = modifiers.get(key);
        return v == null ? 0 : v;
    }
}
