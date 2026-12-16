package dev.backpackarena.core.content;

import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.progression.ProgressionConfig;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** progression.yml: уровни героев, улучшение предметов картами и открытия аккаунта. */
final class ProgressionLoader {

    private static final int FIRST_LEVEL = 1;
    private static final int DEFAULT_LEVEL_XP = 100;

    private final List<String> errors;

    ProgressionLoader(@NotNull List<String> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @NotNull
    ProgressionConfig load(@Nullable Map<String, Object> rawFile) {
        Map<String, Object> file = ConfigValues.orEmpty(rawFile);
        Map<String, Object> unlocks = ConfigValues.map(file.get("account-unlocks"));
        return new ProgressionConfig(List.copyOf(heroLevels(file)), upgrades(ConfigValues.map(file.get("item-upgrades"))),
                ConfigValues.integer(unlocks, "banish-level", 12));
    }

    private List<ProgressionConfig.HeroLevel> heroLevels(Map<String, Object> file) {
        TreeMap<Integer, Object> byNumber = new TreeMap<>();
        ConfigValues.map(file.get("hero-levels")).forEach((number, raw) -> byNumber.put(Integer.parseInt(number), raw));

        List<ProgressionConfig.HeroLevel> levels = new ArrayList<>();
        int expected = FIRST_LEVEL;
        for (Map.Entry<Integer, Object> entry : byNumber.entrySet()) {
            if (entry.getKey() != expected) {
                errors.add("progression.yml: hero-levels должны идти подряд с 1, нет уровня " + expected);
                break;
            }
            expected++;
            levels.add(heroLevel(entry.getKey(), ConfigValues.map(entry.getValue())));
        }
        if (levels.isEmpty()) {
            levels.add(new ProgressionConfig.HeroLevel(FIRST_LEVEL, DEFAULT_LEVEL_XP, "", Map.of(), false));
        }
        return levels;
    }

    private static ProgressionConfig.HeroLevel heroLevel(int number, Map<String, Object> section) {
        Map<String, Double> bonus = new LinkedHashMap<>();
        ConfigValues.map(section.get("bonus")).forEach((key, value) -> bonus.put(key, ConfigValues.num(value)));
        return new ProgressionConfig.HeroLevel(number, ConfigValues.integer(section, "xp", DEFAULT_LEVEL_XP),
                ConfigValues.str(section, "text", ""), bonus, ConfigValues.bool(section, "mastery", false));
    }

    private ProgressionConfig.Upgrades upgrades(Map<String, Object> section) {
        List<Integer> cardCost = ConfigValues.integers(section.get("card-cost"));
        EnumMap<Rarity, Double> multiplier = new EnumMap<>(Rarity.class);
        ConfigValues.map(section.get("rarity-multiplier")).forEach((rarity, value) ->
                multiplier.put(ConfigValues.enumOf(Rarity.class, rarity), ConfigValues.num(value)));
        int maxLevel = ConfigValues.integer(section, "max-level", 5);
        if (cardCost.size() < maxLevel - 1) {
            errors.add("progression.yml: item-upgrades.card-cost нужно " + (maxLevel - 1) + " чисел (уровни 2.."
                    + maxLevel + ")");
        }
        return new ProgressionConfig.Upgrades(maxLevel, ConfigValues.num(section, "bonus-per-level", 0.1),
                List.copyOf(cardCost), multiplier);
    }
}
