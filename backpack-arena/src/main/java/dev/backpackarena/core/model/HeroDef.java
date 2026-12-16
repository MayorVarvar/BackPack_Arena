package dev.backpackarena.core.model;

import java.util.List;

/**
 * Герой из heroes.yml.
 *
 * @param role          роль одним словом для плашки под именем (Танк, Маг…); пусто — титул
 * @param startingBags  сумки, которые ставятся в рюкзак в начале матча
 * @param startingItems предметы, которые кладутся в стартовые сумки (или в хранилище)
 * @param color         акцентный цвет героя (RGB) для меню
 * @param unlockGems    цена открытия в самоцветах (0 — доступен сразу)
 * @param mastery       стартовые эффекты, которые открываются на уровне мастерства героя
 */
public record HeroDef(String id, String name, String title, String role, String description, String material, int color,
                      double maxHp, double startArmor, double maxStamina, double staminaRegen,
                      double maxMana, double manaRegen, double critChance, double critMultiplier,
                      double saleChance, AbilityDef ability,
                      List<String> startingBags, List<String> startingItems,
                      int unlockGems, List<EffectDef> mastery) {
}
