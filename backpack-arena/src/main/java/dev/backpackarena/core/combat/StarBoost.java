package dev.backpackarena.core.combat;

import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.StarBonus;
import dev.backpackarena.core.model.WeaponStats;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.jetbrains.annotations.NotNull;

/** Бонусы, которые предмет набрал со звёздных клеток (★) соседей: бонусы от разных предметов складываются. */
final class StarBoost {

    private static final double FULL_CHANCE = 1;

    private double damage;
    private double speed;
    private double crit;
    private double accuracy;
    private double power;

    void add(@NotNull StarBonus.Stat stat, double amount) {
        switch (stat) {
            case DAMAGE -> damage += amount;
            case SPEED -> speed += amount;
            case CRIT -> crit += amount;
            case ACCURACY -> accuracy += amount;
            case POWER -> power += amount;
        }
    }

    /**
     * Предмет с учётом звёзд: эффекты {@code per-star} умножаются на число подходящих предметов на его
     * звёздах (ноль — эффект пропадает), сила эффектов и оружие — на набранные бонусы.
     *
     * @param starCount сколько предметов на звёздах предмета подходит под фильтр
     */
    @NotNull
    ItemDef applyTo(@NotNull ItemDef def, @NotNull ToIntFunction<String> starCount) {
        boolean perStar = def.effects().stream().anyMatch(effect -> effect.perStar() != null);
        if (!perStar && !any()) return def;

        List<EffectDef> effects = new ArrayList<>();
        for (EffectDef effect : def.effects()) {
            double amount = effect.amount();
            if (effect.perStar() != null) {
                int count = starCount.applyAsInt(effect.perStar());
                if (count == 0) continue;

                amount *= count;
            }
            amount *= 1 + power;
            effects.add(new EffectDef(effect.trigger(), effect.action(), amount, effect.chance(), effect.manaCost(),
                    effect.interval()));
        }
        return def.withCombat(boosted(def.weapon()), effects);
    }

    private boolean any() {
        return boostsWeapon() || power != 0;
    }

    private boolean boostsWeapon() {
        return damage != 0 || speed != 0 || crit != 0 || accuracy != 0;
    }

    private WeaponStats boosted(WeaponStats weapon) {
        if (weapon == null || !boostsWeapon()) return weapon;

        return new WeaponStats(weapon.minDamage() + damage, weapon.maxDamage() + damage,
                weapon.cooldown() / (1 + Math.max(0, speed)), weapon.stamina(),
                Math.min(FULL_CHANCE, weapon.accuracy() + accuracy), Math.min(FULL_CHANCE, weapon.critChance() + crit),
                weapon.ranged(), weapon.pet());
    }
}
