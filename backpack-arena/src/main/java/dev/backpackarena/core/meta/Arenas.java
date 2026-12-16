package dev.backpackarena.core.meta;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Арены по возрастанию порога кубков и правила открытия предметов. */
public record Arenas(List<ArenaDef> list) {

    public Arenas {
        list = List.copyOf(list);
    }

    /** Индекс текущей арены игрока с {@code trophies} кубками (0 — первая). */
    public int current(int trophies) {
        int idx = 0;
        for (int i = 0; i < list.size(); i++) {
            if (trophies >= list.get(i).trophies()) {
                idx = i;
            }
        }
        return idx;
    }

    /** Предметы ещё не открытых арен — их нет в магазине матча и в выборе уникального. */
    public Set<String> locked(int trophies) {
        Set<String> locked = new HashSet<>();
        for (ArenaDef a : list) {
            if (trophies < a.trophies()) {
                locked.addAll(a.items());
            }
        }
        return locked;
    }

    /** Арена, на которой открывается предмет, или null — предмет доступен сразу. */
    public ArenaDef arenaOf(String itemId) {
        for (ArenaDef a : list) {
            if (a.items().contains(itemId)) return a;
        }
        return null;
    }

    /** Арены, открытые при переходе с {@code before} на {@code after} кубков. */
    public List<ArenaDef> reached(int before, int after) {
        List<ArenaDef> result = new ArrayList<>();
        for (ArenaDef a : list) {
            if (before < a.trophies() && after >= a.trophies()) {
                result.add(a);
            }
        }
        return result;
    }
}
