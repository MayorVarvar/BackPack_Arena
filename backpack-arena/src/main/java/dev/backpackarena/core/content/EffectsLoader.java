package dev.backpackarena.core.content;

import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.Modifiers;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Эффекты и модификаторы — общие для предметов, мастерства героев, реликвий и даров. */
final class EffectsLoader {

    private final List<String> errors;

    EffectsLoader(@NotNull List<String> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @NotNull
    List<EffectDef> effects(@NotNull String owner, @Nullable Object raw) {
        List<EffectDef> effects = new ArrayList<>();
        for (Object element : ConfigValues.list(raw)) {
            Map<String, Object> section = ConfigValues.map(element);
            try {
                effects.add(effect(owner, section));
            } catch (RuntimeException e) {
                errors.add(owner + ": неверный эффект " + section + " (" + e.getMessage() + ")");
            }
        }
        return effects;
    }

    /** Модификаторы реликвии или дара: неизвестный ключ — ошибка конфига (опечатка молча не работала бы). */
    @NotNull
    Map<String, Double> modifiers(@NotNull String owner, @Nullable Object raw) {
        Map<String, Double> modifiers = new LinkedHashMap<>();
        ConfigValues.map(raw).forEach((key, value) -> {
            if (!Modifiers.KEYS.contains(key)) errors.add(owner + ": неизвестный модификатор " + key);
            modifiers.put(key, ConfigValues.num(value));
        });
        return modifiers;
    }

    private EffectDef effect(String owner, Map<String, Object> section) {
        EffectDef.Trigger trigger = ConfigValues.enumOf(EffectDef.Trigger.class,
                ConfigValues.str(section, "trigger", "START"));
        EffectDef.Action action = ConfigValues.enumOf(EffectDef.Action.class,
                ConfigValues.str(section, "action", "ARMOR"));
        double interval = ConfigValues.num(section, "interval", 0);
        if (trigger == EffectDef.Trigger.TIMER && interval <= 0) {
            errors.add(owner + ": эффект TIMER требует interval > 0");
        }
        return new EffectDef(trigger, action, ConfigValues.num(section, "amount", 1),
                ConfigValues.num(section, "chance", 1), ConfigValues.integer(section, "mana", 0), interval,
                (String) section.get("per-star"));
    }
}
