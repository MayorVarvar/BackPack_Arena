package dev.backpackarena.core.model;

import java.util.Locale;
import java.util.Map;

/**
 * Бонус предмета тем, кто стоит на его звёздных клетках (★) и подходит под {@code filter}.
 *
 * @param filter any, категория (weapon, armor, food, potion, pet, magic, material, accessory) или метка (melee, fire…)
 * @param amount DAMAGE — +урон, SPEED — доля ускорения атак, CRIT/ACCURACY — доля, POWER — доля силы эффектов
 */
public record StarBonus(String filter, Stat stat, double amount) {

    public enum Stat {
        DAMAGE, SPEED, CRIT, ACCURACY, POWER;

        public static Stat parse(String s) {
            return valueOf(s.trim().toUpperCase(Locale.ROOT));
        }
    }

    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("any", "любой предмет"), Map.entry("weapon", "оружие"), Map.entry("armor", "броня"),
            Map.entry("food", "еда"), Map.entry("potion", "зелье"), Map.entry("pet", "питомец"),
            Map.entry("magic", "магия"), Map.entry("material", "материал"), Map.entry("accessory", "аксессуар"),
            Map.entry("melee", "ближнее оружие"), Map.entry("ranged", "дальнее оружие"),
            Map.entry("nature", "природный предмет"), Map.entry("fire", "огненный предмет"),
            Map.entry("ice", "ледяной предмет"), Map.entry("swarm", "рой"));

    /** Подходит ли предмет под фильтр: any, категория или метка. */
    public static boolean matches(String filter, ItemDef def) {
        if (filter == null || filter.equals("any")) return !def.isBag();
        return def.category().name().equalsIgnoreCase(filter) || def.tags().contains(filter);
    }

    public static String filterName(String filter) {
        return NAMES.getOrDefault(filter == null ? "any" : filter, filter);
    }

    public String describe() {
        String what = switch (stat) {
            case DAMAGE -> "+" + fmt(amount) + " урона";
            case SPEED -> "атаки быстрее на " + Math.round(amount * 100) + "%";
            case CRIT -> "+" + Math.round(amount * 100) + "% крита";
            case ACCURACY -> "+" + Math.round(amount * 100) + "% точности";
            case POWER -> "эффекты сильнее на " + Math.round(amount * 100) + "%";
        };
        return "★ " + filterName(filter) + ": " + what;
    }

    private static String fmt(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
