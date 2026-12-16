package dev.backpackarena.core.combat.engine;

import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.EffectDef.Action;
import dev.backpackarena.core.model.EffectDef.Trigger;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.WeaponStats;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * Сводка сборки для экрана рюкзака: что герой, реликвии и предметы рюкзака дают в бою, в средних
 * числах. Характеристики героя берутся так же, как в бою ({@link FighterStats}), поэтому экран
 * показывает то, с чем игрок выйдет на арену.
 *
 * @param damage  урон в секунду всего оружия и питомцев: средний удар × меткость × крит / перезарядка
 * @param defense броня в начале боя: герой, реликвии, мастерство и эффекты «в начале боя»
 * @param block   сколько урона щиты в среднем снимают с одной атаки противника
 * @param heal    лечение в секунду: эффекты по таймеру и «при попадании»
 * @param stamina запас выносливости
 * @param crit    шанс крита героя, 0..1 (у оружия может быть свой сверху)
 */
public record BuildSummary(double damage, double defense, double block, double heal, double stamina, double crit) {

    @NotNull
    public static BuildSummary of(@NotNull FighterSpec spec) {
        Objects.requireNonNull(spec, "spec");
        FighterStats stats = FighterStats.of(spec);
        Totals totals = new Totals(stats.startArmor());
        for (ItemDef item : spec.items()) {
            WeaponStats weapon = item.weapon();
            double hitsPerSecond = weapon == null ? 0 : hitsPerSecond(weapon, stats);
            if (weapon != null) {
                totals.damage += averageHit(weapon, stats) * hitsPerSecond;
            }
            for (EffectDef effect : item.effects()) {
                totals.add(effect, hitsPerSecond);
            }
        }
        // мастерство срабатывает один раз в начале боя, какой бы ни был триггер
        for (EffectDef effect : spec.startEffects()) {
            if (effect.action() == Action.ARMOR) totals.defense += effect.amount() * effect.chance();
        }
        for (EffectDef effect : spec.giftEffects()) {
            totals.add(effect, 0);
        }
        return new BuildSummary(totals.damage, totals.defense, totals.block, totals.heal, stats.maxStamina(),
                stats.critChance());
    }

    /** Попадания в секунду: меткость (с бонусом реликвий, не выше 100%) / перезарядка. */
    private static double hitsPerSecond(WeaponStats weapon, FighterStats stats) {
        if (weapon.cooldown() <= 0) return 0;
        double accuracy = Math.min(1, weapon.accuracy() + stats.accuracyBonus());
        return accuracy / weapon.cooldown();
    }

    /** Средний урон попадания с учётом питомцев и критов. */
    private static double averageHit(WeaponStats weapon, FighterStats stats) {
        double hit = weapon.averageDamage() * (weapon.pet() ? stats.petDamageMultiplier() : 1);
        double critChance = Math.min(1, weapon.critChance() + stats.critChance());
        return hit * (1 + critChance * (stats.critMultiplier() - 1));
    }

    /** Накопитель сводки; эффекты, которые не меняют эти шесть чисел, пропускаются. */
    private static final class Totals {
        private double damage;
        private double defense;
        private double block;
        private double heal;

        private Totals(double startArmor) {
            this.defense = startArmor;
        }

        /** @param hitsPerSecond попадания в секунду предмета-источника (0 — не атакует) */
        private void add(EffectDef effect, double hitsPerSecond) {
            double expected = effect.amount() * effect.chance();
            if (effect.action() == Action.ARMOR && effect.trigger() == Trigger.START) {
                defense += expected;
            } else if (effect.action() == Action.BLOCK && effect.trigger() == Trigger.ON_ATTACKED) {
                block += expected;
            } else if (effect.action() == Action.HEAL && effect.trigger() == Trigger.TIMER && effect.interval() > 0) {
                heal += expected / effect.interval();
            } else if (effect.action() == Action.HEAL && effect.trigger() == Trigger.ON_HIT) {
                heal += expected * hitsPerSecond;
            }
        }
    }
}
