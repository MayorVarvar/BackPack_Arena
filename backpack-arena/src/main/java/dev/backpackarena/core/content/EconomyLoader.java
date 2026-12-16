package dev.backpackarena.core.content;

import dev.backpackarena.core.combat.CombatConfig;
import dev.backpackarena.core.economy.EconomyConfig;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.RecipeDef;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.jetbrains.annotations.NotNull;

/** economy.yml, combat.yml и recipes.yml: числа матча, боя и рецепты. */
final class EconomyLoader {

    private final List<String> errors;

    EconomyLoader(@NotNull List<String> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @NotNull
    List<RecipeDef> recipes(@NotNull Map<String, Object> root) {
        List<RecipeDef> recipes = new ArrayList<>();
        root.forEach((id, raw) -> {
            Map<String, Object> section = ConfigValues.map(raw);
            recipes.add(new RecipeDef(id, ConfigValues.strings(section.get("ingredients")),
                    ConfigValues.str(section, "result", "")));
        });
        return recipes;
    }

    @NotNull
    EconomyConfig economy(@NotNull Map<String, Object> file) {
        Map<String, Object> income = ConfigValues.map(file.get("income"));
        Map<String, Object> shop = ConfigValues.map(file.get("shop"));
        Map<String, Object> match = ConfigValues.map(file.get("match"));
        Map<String, Object> rewards = ConfigValues.map(file.get("rewards"));
        return new EconomyConfig(
                ConfigValues.integer(income, "start-gold", 10), ConfigValues.integer(income, "base", 8),
                ConfigValues.integer(income, "growth", 1), ConfigValues.integer(income, "max", 14),
                ConfigValues.integer(income, "win-bonus", 2), ConfigValues.integer(income, "streak-bonus", 1),
                ConfigValues.integer(income, "streak-cap", 3),
                ConfigValues.num(shop, "sell-ratio", 0.5), ConfigValues.num(shop, "sale-discount", 0.33),
                ConfigValues.integer(shop, "size", 5), rerollCosts(shop),
                ConfigValues.integer(shop, "craft-hammer-base", 5), ConfigValues.integer(shop, "craft-hammer-step", 5),
                ConfigValues.integer(shop, "banish-base", 1), ConfigValues.integer(shop, "banish-step", 1),
                ConfigValues.integer(match, "lives", 4), ConfigValues.integer(match, "wins-to-finish", 10),
                ConfigValues.integer(match, "relic-round", 5), ConfigValues.integer(match, "relic-choices", 3),
                ConfigValues.integer(match, "max-relics", 3),
                ConfigValues.integer(match, "unique-round", 9), ConfigValues.integer(match, "unique-choices", 2),
                ConfigValues.integer(match, "unique-reroll-cost", 10),
                ConfigValues.integer(match, "storage-size", 27),
                rarityWeights(shop),
                new EconomyConfig.Rewards(ConfigValues.integer(rewards, "xp-per-win", 20),
                        ConfigValues.integer(rewards, "xp-per-match", 30),
                        ConfigValues.integer(rewards, "gems-per-win", 1),
                        ConfigValues.integer(rewards, "gems-full-run", 10),
                        ConfigValues.integer(rewards, "cards-per-match", 3),
                        ConfigValues.integer(rewards, "cards-per-win", 1),
                        ConfigValues.integer(rewards, "cards-full-run", 5)));
    }

    @NotNull
    CombatConfig combat(@NotNull Map<String, Object> file) {
        CombatConfig defaults = CombatConfig.defaults();
        Map<String, Object> status = ConfigValues.map(file.get("status"));
        return new CombatConfig(
                ConfigValues.num(file, "tick", defaults.tick()),
                ConfigValues.num(file, "max-duration", defaults.maxDuration()),
                ConfigValues.num(file, "status-interval", defaults.statusInterval()),
                ConfigValues.num(file, "fatigue-start", defaults.fatigueStart()),
                ConfigValues.num(file, "fatigue-damage", defaults.fatigueDamage()),
                ConfigValues.num(status, "burn-damage", defaults.burnDamage()),
                ConfigValues.num(status, "burn-decay", defaults.burnDecay()),
                ConfigValues.num(status, "burn-cap", defaults.burnCap()),
                ConfigValues.num(status, "poison-damage", defaults.poisonDamage()),
                ConfigValues.num(status, "poison-cap", defaults.poisonCap()),
                ConfigValues.num(status, "chill-slow", defaults.chillSlow()),
                ConfigValues.num(status, "chill-decay", defaults.chillDecay()),
                ConfigValues.num(status, "chill-cap", defaults.chillCap()),
                ConfigValues.num(status, "haste-speed", defaults.hasteSpeed()),
                ConfigValues.num(status, "haste-decay", defaults.hasteDecay()),
                ConfigValues.num(status, "haste-cap", defaults.hasteCap()),
                ConfigValues.num(status, "stun-seconds", defaults.stunSeconds()),
                ConfigValues.num(status, "stun-cap", defaults.stunCap()),
                ConfigValues.num(status, "empower-damage", defaults.empowerDamage()),
                ConfigValues.num(status, "empower-cap", defaults.empowerCap()),
                ConfigValues.num(status, "thorns-cap", defaults.thornsCap()),
                ConfigValues.num(status, "lifesteal-cap", defaults.lifestealCap()),
                ConfigValues.num(status, "armor-cap", defaults.armorCap()),
                ConfigValues.num(file, "min-speed", defaults.minSpeed()),
                ConfigValues.num(file, "max-speed", defaults.maxSpeed()),
                ConfigValues.integer(file, "max-logged-events", defaults.maxLoggedEvents()));
    }

    /** Веса редкостей магазина по раундам; без них магазин продаёт только обычные предметы. */
    private TreeMap<Integer, EnumMap<Rarity, Double>> rarityWeights(Map<String, Object> shop) {
        TreeMap<Integer, EnumMap<Rarity, Double>> weights = new TreeMap<>();
        ConfigValues.map(shop.get("rarity-weights")).forEach((round, raw) -> {
            EnumMap<Rarity, Double> byRarity = new EnumMap<>(Rarity.class);
            ConfigValues.map(raw).forEach((rarity, weight) ->
                    byRarity.put(ConfigValues.enumOf(Rarity.class, rarity), ConfigValues.num(weight)));
            weights.put(Integer.parseInt(round), byRarity);
        });
        if (!weights.isEmpty()) return weights;

        errors.add("economy.yml: shop.rarity-weights пуст");
        EnumMap<Rarity, Double> onlyCommon = new EnumMap<>(Rarity.class);
        onlyCommon.put(Rarity.COMMON, 1.0);
        weights.put(1, onlyCommon);
        return weights;
    }

    private static List<Integer> rerollCosts(Map<String, Object> shop) {
        List<Integer> costs = ConfigValues.integers(shop.get("reroll-costs"));
        if (costs.isEmpty()) costs.add(1);
        return costs;
    }
}
