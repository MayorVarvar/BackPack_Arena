package dev.backpackarena.core.meta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Достижения (achievements.yml): ступени по счётчикам профиля в нескольких категориях.
 * Достигнутое забирают кнопкой: очки достижений и монеты. Забранные id хранит профиль.
 */
public record Achievements(List<Category> categories) {

    /** Счётчик профиля, по которому считается достижение. */
    public enum Stat {
        MATCHES("Сыграно матчей"),
        FIGHT_WINS("Побед в боях"),
        BEST_RUN("Лучший забег, побед"),
        FLAWLESS("Безупречных забегов"),
        TROPHIES("Кубков"),
        HEROES("Открыто героев"),
        UPGRADES("Улучшений предметов"),
        SEASON_LEVEL("Уровень сезона");

        private final String label;

        Stat(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record Def(String id, String name, Stat stat, int target, int points, int coins) {
    }

    public record Category(String id, String name, String icon, List<Def> list) {
    }

    public static final Achievements NONE = new Achievements(List.of());

    public List<Def> all() {
        List<Def> out = new ArrayList<>();
        categories.forEach(c -> out.addAll(c.list()));
        return out;
    }

    public Def get(String id) {
        for (Def d : all()) {
            if (d.id().equals(id)) return d;
        }
        return null;
    }

    /** Все очки всех достижений — для «очки достижений: N / max». */
    public int maxPoints() {
        return all().stream().mapToInt(Def::points).sum();
    }

    public static int points(Achievements a, Set<String> claimed) {
        return a.all().stream().filter(d -> claimed.contains(d.id())).mapToInt(Def::points).sum();
    }

    /** Достигнуто, но не забрано. */
    public int ready(Map<Stat, Integer> stats, Set<String> claimed) {
        int n = 0;
        for (Def d : all()) {
            if (!claimed.contains(d.id()) && stats.getOrDefault(d.stat(), 0) >= d.target()) {
                n++;
            }
        }
        return n;
    }

    /** Доля забранных в категории, 0..100. */
    public static int percent(Category c, Set<String> claimed) {
        if (c.list().isEmpty()) return 0;
        long got = c.list().stream().filter(d -> claimed.contains(d.id())).count();
        return (int) (100 * got / c.list().size());
    }

    /** Разбор achievements.yml: categories → {name, icon, list: [{id, name, stat, target, points, coins}]}. */
    public static Achievements parse(Map<String, Object> root, List<String> errors) {
        if (root == null || !(root.get("categories") instanceof Map<?, ?> cats)) return NONE;
        List<Category> out = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : cats.entrySet()) {
            String cid = String.valueOf(e.getKey());
            if (!(e.getValue() instanceof Map<?, ?> c)) continue;
            List<Def> list = new ArrayList<>();
            if (c.get("list") instanceof List<?> raw) {
                for (Object o : raw) {
                    if (!(o instanceof Map<?, ?> d)) continue;
                    String id = String.valueOf(d.get("id"));
                    if (seen.put(id, true) != null) {
                        errors.add("achievements.yml: повтор id " + id);
                    }
                    Stat stat;
                    try {
                        stat = Stat.valueOf(String.valueOf(d.get("stat")).toUpperCase(java.util.Locale.ROOT));
                    } catch (IllegalArgumentException ex) {
                        errors.add("achievements.yml: " + id + " — неизвестный stat " + d.get("stat"));
                        continue;
                    }
                    list.add(new Def(id, String.valueOf(d.get("name")), stat, intOf(d.get("target")),
                            intOf(d.get("points")), intOf(d.get("coins"))));
                }
            }
            out.add(new Category(cid, String.valueOf(c.get("name")), c.get("icon") == null ? "tile_trophy"
                    : String.valueOf(c.get("icon")), List.copyOf(list)));
        }
        return new Achievements(List.copyOf(out));
    }

    private static int intOf(Object o) {
        return o instanceof Number n ? n.intValue() : 0;
    }
}
