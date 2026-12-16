package dev.backpackarena.core.model;

import java.util.List;
import java.util.Set;

/**
 * Определение предмета из items.yml.
 *
 * @param hero     id героя, которому доступен предмет (null — общий)
 * @param weapon   null, если предмет не атакует
 * @param tags     свободные метки для синергий (например "nature", "fire")
 * @param inShop   false — предмет нельзя купить, только скрафтить или получить наградой
 * @param starBonuses бонусы предметам на звёздных клетках (★) формы
 */
public record ItemDef(String id, String name, String description, Rarity rarity, ItemCategory category,
                      String material, Shape shape, int price, boolean rotatable, String hero,
                      WeaponStats weapon, List<EffectDef> effects, Set<String> tags, boolean inShop,
                      List<StarBonus> starBonuses) {

    public ItemDef {
        starBonuses = starBonuses == null ? List.of() : List.copyOf(starBonuses);
    }

    public ItemDef withCombat(WeaponStats newWeapon, List<EffectDef> newEffects) {
        return new ItemDef(id, name, description, rarity, category, material, shape, price, rotatable, hero,
                newWeapon, newEffects, tags, inShop, starBonuses);
    }

    public boolean isBag() {
        return category == ItemCategory.BAG;
    }

    public boolean attacks() {
        return weapon != null;
    }

    public boolean availableFor(String heroId) {
        return hero == null || hero.equals(heroId);
    }

    public int sellPrice(double ratio) {
        return (int) Math.ceil(price * ratio);
    }

    /**
     * Предмет на уровне улучшения {@code level}: урон оружия и сила эффектов растут на
     * {@code bonusPerLevel} за каждый уровень выше первого. Цена, форма и КД не меняются.
     */
    public ItemDef atLevel(int level, double bonusPerLevel) {
        if (level <= 1 || bonusPerLevel == 0) return this;
        double factor = 1 + bonusPerLevel * (level - 1);
        WeaponStats w = weapon == null ? null : new WeaponStats(weapon.minDamage() * factor,
                weapon.maxDamage() * factor, weapon.cooldown(), weapon.stamina(), weapon.accuracy(),
                weapon.critChance(), weapon.ranged(), weapon.pet());
        List<EffectDef> scaled = effects.stream()
                .map(e -> e.withAmount(e.amount() * factor))
                .toList();
        return withCombat(w, scaled);
    }
}
