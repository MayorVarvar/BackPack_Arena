package dev.backpackarena.core.content;

import dev.backpackarena.core.model.AbilityDef;
import dev.backpackarena.core.model.HeroDef;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** heroes.yml: герои, их характеристики, способность и мастерство. */
final class HeroesLoader {

    private static final String DEFAULT_COLOR = "#F2C14E";
    private static final int HEX = 16;

    private final List<String> errors;
    private final EffectsLoader effects;

    HeroesLoader(@NotNull List<String> errors, @NotNull EffectsLoader effects) {
        this.errors = Objects.requireNonNull(errors, "errors");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    @NotNull
    Map<String, HeroDef> load(@NotNull Map<String, Object> root) {
        Map<String, HeroDef> heroes = new LinkedHashMap<>();
        root.forEach((id, raw) -> {
            try {
                heroes.put(id, hero(id, ConfigValues.map(raw)));
            } catch (RuntimeException e) {
                errors.add("heroes." + id + ": " + e.getMessage());
            }
        });
        return heroes;
    }

    private HeroDef hero(String id, Map<String, Object> section) {
        Map<String, Object> stats = ConfigValues.map(section.get("stats"));
        AbilityDef ability = ability(ConfigValues.map(section.get("ability")));
        return new HeroDef(id, ConfigValues.str(section, "name", id), ConfigValues.str(section, "title", ""),
                ConfigValues.str(section, "role", ""), ConfigValues.str(section, "description", ""), ConfigValues.str(section, "material", "PLAYER_HEAD"),
                Integer.parseInt(ConfigValues.str(section, "color", DEFAULT_COLOR).replace("#", ""), HEX),
                ConfigValues.num(stats, "max-hp", 50), ConfigValues.num(stats, "start-armor", 0),
                ConfigValues.num(stats, "max-stamina", 5), ConfigValues.num(stats, "stamina-regen", 1),
                ConfigValues.num(stats, "max-mana", 0), ConfigValues.num(stats, "mana-regen", 0),
                ConfigValues.num(stats, "crit-chance", 0), ConfigValues.num(stats, "crit-multiplier", 2),
                ConfigValues.num(stats, "sale-chance", 0.1), ability,
                ConfigValues.strings(section.get("starting-bags")), ConfigValues.strings(section.get("starting-items")),
                ConfigValues.integer(section, "unlock-gems", 0),
                effects.effects("heroes." + id + ".mastery", section.get("mastery")));
    }

    private static AbilityDef ability(Map<String, Object> section) {
        Map<String, Double> params = new LinkedHashMap<>();
        ConfigValues.map(section.get("params")).forEach((key, value) -> params.put(key, ConfigValues.num(value)));
        return new AbilityDef(
                ConfigValues.enumOf(AbilityDef.Type.class, ConfigValues.str(section, "type", "IRON_GUARD")),
                ConfigValues.str(section, "name", "Способность"), ConfigValues.str(section, "description", ""),
                ConfigValues.num(section, "cooldown", 10), params);
    }
}
