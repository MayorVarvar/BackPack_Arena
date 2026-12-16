package dev.backpackarena.core.content;

import dev.backpackarena.core.model.EffectDef;
import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.model.Gifts;
import dev.backpackarena.core.model.Rarity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** gifts.yml: дары сезона и их уровни. */
final class GiftsLoader {

    private static final int MIN_CHOICES = 1;

    private final List<String> errors;
    private final EffectsLoader effects;

    GiftsLoader(@NotNull List<String> errors, @NotNull EffectsLoader effects) {
        this.errors = Objects.requireNonNull(errors, "errors");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    @NotNull
    Gifts load(@Nullable Map<String, Object> file) {
        if (file == null) return Gifts.NONE;

        Map<String, GiftDef> gifts = new LinkedHashMap<>();
        ConfigValues.map(file.get("gifts")).forEach((id, raw) -> {
            Map<String, Object> section = ConfigValues.map(raw);
            List<GiftDef.Level> levels = levels(id, ConfigValues.list(section.get("levels")));
            if (levels.isEmpty()) {
                errors.add("gifts." + id + ": нет уровней");
                return;
            }
            gifts.put(id, new GiftDef(id, ConfigValues.str(section, "name", id),
                    ConfigValues.str(section, "material", "CHEST"), levels));
        });
        return new Gifts(Math.max(MIN_CHOICES, ConfigValues.integer(file, "choices", 3)), gifts,
                ConfigValues.bool(file, "enabled", true));
    }

    private List<GiftDef.Level> levels(String giftId, List<Object> raw) {
        List<GiftDef.Level> levels = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            levels.add(level("gifts." + giftId + ".levels[" + (i + 1) + "]", ConfigValues.map(raw.get(i))));
        }
        return levels;
    }

    private GiftDef.Level level(String where, Map<String, Object> section) {
        List<EffectDef> levelEffects = effects.effects(where, section.get("effects"));
        for (EffectDef effect : levelEffects) {
            if (effect.trigger() == EffectDef.Trigger.ON_HIT || effect.trigger() == EffectDef.Trigger.ON_CRIT) {
                errors.add(where + ": у дара нет оружия — ON_HIT и ON_CRIT не сработают");
            }
        }
        Map<String, Object> shop = ConfigValues.map(section.get("shop"));
        Rarity rarity = itemRarity(where, shop);
        return new GiftDef.Level(levelEffects, effects.modifiers(where, section.get("modifiers")),
                new GiftDef.Shop(ConfigValues.integer(shop, "gold", 0), ConfigValues.integer(shop, "rerolls", 0),
                        ConfigValues.num(shop, "sale", 0), ConfigValues.integer(shop, "item-every", 0), rarity));
    }

    private Rarity itemRarity(String where, Map<String, Object> shop) {
        try {
            return ConfigValues.enumOf(Rarity.class, ConfigValues.str(shop, "item-rarity", "COMMON"));
        } catch (IllegalArgumentException e) {
            errors.add(where + ": неизвестная редкость " + shop.get("item-rarity"));
            return Rarity.COMMON;
        }
    }
}
