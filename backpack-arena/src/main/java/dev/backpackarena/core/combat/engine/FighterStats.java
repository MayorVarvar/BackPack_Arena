package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.model.HeroDef;
import org.jetbrains.annotations.NotNull;

/**
 * Характеристики бойца на бой: герой плюс реликвии, бонусы уровня и дар. До конца боя не меняются.
 *
 * @param lifesteal вампиризм с начала боя; {@code thorns} — шипы с начала боя
 */
record FighterStats(double maxHealth, double startArmor, double maxStamina, double staminaRegen, double maxMana,
                    double manaRegen, double critChance, double critMultiplier, double accuracyBonus,
                    double burnBonus, double poisonBonus, double chillBonus, double petDamageMultiplier,
                    double lifesteal, double thorns) {

    private static final String MAX_HEALTH = "max-hp";
    private static final String START_ARMOR = "start-armor";
    private static final String MAX_STAMINA = "max-stamina";
    private static final String STAMINA_REGEN = "stamina-regen";
    private static final String MAX_MANA = "max-mana";
    private static final String MANA_REGEN = "mana-regen";
    private static final String CRIT_CHANCE = "crit";
    private static final String CRIT_DAMAGE = "crit-damage";
    private static final String ACCURACY = "accuracy";
    private static final String BURN_BONUS = "burn-bonus";
    private static final String POISON_BONUS = "poison-bonus";
    private static final String CHILL_BONUS = "chill-bonus";
    private static final String PET_DAMAGE = "pet-damage";
    private static final String LIFESTEAL = "lifesteal";
    private static final String THORNS = "thorns";

    @NotNull
    static FighterStats of(@NotNull FighterSpec spec) {
        HeroDef hero = spec.hero();
        return new FighterStats(
                hero.maxHp() + spec.relicMod(MAX_HEALTH),
                hero.startArmor() + spec.relicMod(START_ARMOR),
                hero.maxStamina() + spec.relicMod(MAX_STAMINA),
                hero.staminaRegen() + spec.relicMod(STAMINA_REGEN),
                hero.maxMana() + spec.relicMod(MAX_MANA),
                hero.manaRegen() + spec.relicMod(MANA_REGEN),
                hero.critChance() + spec.relicMod(CRIT_CHANCE),
                hero.critMultiplier() + spec.relicMod(CRIT_DAMAGE),
                spec.relicMod(ACCURACY),
                spec.relicMod(BURN_BONUS),
                spec.relicMod(POISON_BONUS),
                spec.relicMod(CHILL_BONUS),
                1 + spec.relicMod(PET_DAMAGE),
                spec.relicMod(LIFESTEAL),
                spec.relicMod(THORNS));
    }
}
