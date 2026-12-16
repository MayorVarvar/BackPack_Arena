package dev.backpackarena.core.combat;

import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.RelicDef;
import dev.backpackarena.core.run.RunState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Неизменяемый снимок экипировки перед боем (шаг 1 алгоритма боя из ТЗ):
 * в бою участвуют только предметы, стоящие в рюкзаке; хранилище не учитывается.
 *
 * @param items        предметы уже с учётом уровня улучшения
 * @param bonuses      бонусы уровня героя и модификаторы дара (те же ключи, что у реликвий)
 * @param startEffects эффекты мастерства героя, срабатывают в начале боя
 * @param giftName     дар сезона (null — без дара)
 * @param giftEffects  эффекты дара в бою: START, TIMER, ON_ATTACKED
 * @param delays      задержки в секундах по порядку items. Пустой список означает нулевые задержки.
 */
public record FighterSpec(String name, HeroDef hero, List<ItemDef> items, List<RelicDef> relics,
                          Map<String, Double> bonuses, List<EffectDef> startEffects,
                          String giftName, List<EffectDef> giftEffects, List<Double> delays) {

    public FighterSpec {
        delays = List.copyOf(delays);
        if (!delays.isEmpty() && delays.size() != items.size()) throw new IllegalArgumentException("Число задержек");
        for (double d : delays) if (!(d >= 0 && d <= 3)) throw new IllegalArgumentException("Задержка");
    }

    public FighterSpec(String name, HeroDef hero, List<ItemDef> items, List<RelicDef> relics,
                       Map<String, Double> bonuses, List<EffectDef> startEffects,
                       String giftName, List<EffectDef> giftEffects) {
        this(name, hero, items, relics, bonuses, startEffects, giftName, giftEffects, List.of());
    }

    public double delay(int index) {
        return index < 0 || delays.isEmpty() ? 0 : delays.get(index);
    }

    public FighterSpec(String name, HeroDef hero, List<ItemDef> items, List<RelicDef> relics) {
        this(name, hero, items, relics, Map.of(), List.of());
    }

    public FighterSpec(String name, HeroDef hero, List<ItemDef> items, List<RelicDef> relics,
                       Map<String, Double> bonuses, List<EffectDef> startEffects) {
        this(name, hero, items, relics, bonuses, startEffects, null, List.of());
    }

    public static FighterSpec of(RunState run) {
        // уровни улучшения, затем звёздные клетки (★) — см. StarResolver
        List<ItemDef> items = StarResolver.resolve(run.grid(), run::effective, run.relicMod("star-power"));
        boolean mastery = run.content().progression().masteryAt(run.loadout().heroLevel());
        Map<String, Double> bonuses = new HashMap<>(run.heroBonuses());
        run.decisions().addCombatBonuses(bonuses);
        GiftDef.Level gift = run.giftStats();
        if (gift != null) {
            gift.modifiers().forEach((k, v) -> bonuses.merge(k, v, Double::sum));
        }
        return new FighterSpec(run.ownerName(), run.hero(), List.copyOf(items), List.copyOf(run.relics()),
                Map.copyOf(bonuses), mastery ? run.hero().mastery() : List.of(),
                gift == null ? null : run.gift().name(), gift == null ? List.of() : gift.effects(),
                run.grid().items().stream().map(piece -> piece.item().delaySeconds()).toList());
    }

    /** Сумма модификатора реликвий, бонуса уровня героя и дара. */
    public double relicMod(String key) {
        double sum = bonuses.getOrDefault(key, 0.0);
        for (RelicDef r : relics) {
            sum += r.mod(key);
        }
        return sum;
    }
}
