package dev.backpackarena.core.content;

import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** arenas.yml: арены по трофеям и предметы, которые они открывают. */
final class ArenasLoader {

    private static final int NO_TROPHIES = 0;

    private final List<String> errors;

    ArenasLoader(@NotNull List<String> errors) {
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    @NotNull
    Arenas load(@Nullable Map<String, Object> file, @NotNull Map<String, ItemDef> items,
                @NotNull Map<String, HeroDef> heroes, @NotNull MetaConfig meta) {
        List<ArenaDef> list = new ArrayList<>();
        ConfigValues.section(file, "arenas").forEach((id, raw) ->
                list.add(arena(id, ConfigValues.map(raw), items, meta)));
        list.sort(Comparator.comparingInt(ArenaDef::trophies));

        Arenas arenas = new Arenas(list);
        requireStartersOpen(arenas, heroes);
        return arenas;
    }

    private ArenaDef arena(String id, Map<String, Object> section, Map<String, ItemDef> items, MetaConfig meta) {
        List<String> unlocked = ConfigValues.strings(section.get("items"));
        for (String item : unlocked) {
            if (!items.containsKey(item)) errors.add("arenas." + id + ": неизвестный предмет " + item);
        }
        String chest = (String) section.get("reward-chest");
        if (chest != null && meta.chest(chest) == null) errors.add("arenas." + id + ": неизвестный сундук " + chest);

        String name = ConfigValues.str(section, "name", id);
        return new ArenaDef(id, name, ConfigValues.str(section, "short", name),
                ConfigValues.integer(section, "trophies", 0), chest, unlocked);
    }

    /** Стартовые наборы героев должны быть доступны с первой арены. */
    private void requireStartersOpen(Arenas arenas, Map<String, HeroDef> heroes) {
        Set<String> locked = arenas.locked(NO_TROPHIES);
        for (HeroDef hero : heroes.values()) {
            for (String id : hero.startingItems()) {
                if (locked.contains(id)) {
                    errors.add("arenas.yml: стартовый предмет " + id + " героя " + hero.id() + " закрыт аренами");
                }
            }
            for (String id : hero.startingBags()) {
                if (locked.contains(id)) {
                    errors.add("arenas.yml: стартовая сумка " + id + " героя " + hero.id() + " закрыта аренами");
                }
            }
        }
    }
}
