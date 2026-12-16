package dev.backpackarena.core.content;

import dev.backpackarena.core.model.ItemCategory;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.Shape;
import dev.backpackarena.core.model.StarBonus;
import dev.backpackarena.core.model.WeaponStats;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** items.yml: предметы, их оружие, эффекты и бонусы звёздных клеток. */
final class ItemsLoader {

    private final List<String> errors;
    private final EffectsLoader effects;

    ItemsLoader(@NotNull List<String> errors, @NotNull EffectsLoader effects) {
        this.errors = Objects.requireNonNull(errors, "errors");
        this.effects = Objects.requireNonNull(effects, "effects");
    }

    @NotNull
    Map<String, ItemDef> load(@NotNull Map<String, Object> root) {
        Map<String, ItemDef> items = new LinkedHashMap<>();
        root.forEach((id, raw) -> {
            try {
                items.put(id, item(id, ConfigValues.map(raw)));
            } catch (RuntimeException e) {
                errors.add("items." + id + ": " + e.getMessage());
            }
        });
        return items;
    }

    private ItemDef item(String id, Map<String, Object> section) {
        WeaponStats weapon = weapon(id, section.get("weapon"));
        ItemDef def = new ItemDef(id,
                ConfigValues.str(section, "name", id),
                ConfigValues.str(section, "description", ""),
                ConfigValues.enumOf(Rarity.class, ConfigValues.str(section, "rarity", "COMMON")),
                ConfigValues.enumOf(ItemCategory.class, ConfigValues.str(section, "category", "MATERIAL")),
                ConfigValues.str(section, "material", "PAPER"),
                Shape.parse(ConfigValues.strings(section.get("shape"))),
                ConfigValues.integer(section, "price", 1),
                ConfigValues.bool(section, "rotatable", true),
                (String) section.get("hero"),
                weapon,
                effects.effects(id, section.get("effects")),
                new HashSet<>(ConfigValues.strings(section.get("tags"))),
                ConfigValues.bool(section, "in-shop", true),
                starBonuses(id, section.get("star-bonus")));
        boolean usesStars = !def.starBonuses().isEmpty()
                || def.effects().stream().anyMatch(effect -> effect.perStar() != null);
        if (usesStars && def.shape().stars().isEmpty()) {
            errors.add("items." + id + ": star-bonus / per-star без звёздных клеток (*) в shape");
        }
        return def;
    }

    @Nullable
    private WeaponStats weapon(String id, @Nullable Object raw) {
        if (raw == null) return null;

        Map<String, Object> section = ConfigValues.map(raw);
        List<Object> damage = ConfigValues.list(section.get("damage"));
        WeaponStats weapon = new WeaponStats(ConfigValues.num(damage.get(0)),
                ConfigValues.num(damage.get(damage.size() - 1)),
                ConfigValues.num(section, "cooldown", 2), ConfigValues.num(section, "stamina", 1),
                ConfigValues.num(section, "accuracy", 0.8), ConfigValues.num(section, "crit", 0),
                ConfigValues.bool(section, "ranged", false), ConfigValues.bool(section, "pet", false));
        if (weapon.cooldown() <= 0) errors.add("items." + id + ": cooldown должен быть > 0");
        return weapon;
    }

    private List<StarBonus> starBonuses(String owner, @Nullable Object raw) {
        List<StarBonus> bonuses = new ArrayList<>();
        for (Object element : ConfigValues.list(raw)) {
            Map<String, Object> section = ConfigValues.map(element);
            try {
                bonuses.add(new StarBonus(ConfigValues.str(section, "filter", "any"),
                        StarBonus.Stat.parse(ConfigValues.str(section, "stat", "")),
                        ConfigValues.num(section, "amount", 0)));
            } catch (RuntimeException e) {
                errors.add(owner + ": неверный star-bonus " + section);
            }
        }
        return bonuses;
    }
}
