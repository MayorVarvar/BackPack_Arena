package dev.backpackarena.core.content;

import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.RelicDef;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** relics.yml: реликвии и их модификаторы. */
final class RelicsLoader {

    private final List<String> errors;
    private final EffectsLoader effects;

    RelicsLoader(@NotNull List<String> errors, @NotNull EffectsLoader effects) {
        this.errors = Objects.requireNonNull(errors, "errors");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    @NotNull
    Map<String, RelicDef> load(@NotNull Map<String, Object> root) {
        Map<String, RelicDef> relics = new LinkedHashMap<>();
        root.forEach((id, raw) -> {
            Map<String, Object> section = ConfigValues.map(raw);
            try {
                relics.put(id, new RelicDef(id, ConfigValues.str(section, "name", id),
                        ConfigValues.str(section, "description", ""),
                        ConfigValues.str(section, "material", "NETHER_STAR"),
                        ConfigValues.enumOf(Rarity.class, ConfigValues.str(section, "rarity", "EPIC")),
                        (String) section.get("hero"),
                        effects.modifiers("relics." + id, section.get("modifiers"))));
            } catch (RuntimeException e) {
                errors.add("relics." + id + ": " + e.getMessage());
            }
        });
        return relics;
    }
}
