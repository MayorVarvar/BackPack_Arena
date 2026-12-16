package dev.backpackarena.core.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Дары сезона из gifts.yml.
 *
 * @param choices сколько даров предлагается на выбор в начале матча
 * @param enabled false — дары выключены (gifts.yml: enabled): в матче их не выбирают, боты их не берут
 */
public record Gifts(int choices, Map<String, GiftDef> all, boolean enabled) {

    public static final Gifts NONE = new Gifts(0, Map.of(), false);

    public Gifts {
        all = Collections.unmodifiableMap(new LinkedHashMap<>(all));
    }

    public Gifts(int choices, Map<String, GiftDef> all) {
        this(choices, all, true);
    }

    public GiftDef get(String id) {
        return all.get(id);
    }

    /** Даров в матче нет: выключены или не заданы. */
    public boolean isEmpty() {
        return !enabled || all.isEmpty();
    }

    public List<GiftDef> list() {
        return List.copyOf(all.values());
    }
}
