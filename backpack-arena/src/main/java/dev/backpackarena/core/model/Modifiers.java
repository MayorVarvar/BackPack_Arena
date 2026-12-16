package dev.backpackarena.core.model;

import java.util.Locale;
import java.util.Set;

/** Ключи модификаторов реликвий, уровней героя и даров и их описание для подсказок. */
public final class Modifiers {

    /** Все ключи, которые понимает бой. */
    public static final Set<String> KEYS = Set.of("max-hp", "start-armor", "max-mana", "mana-regen", "max-stamina",
            "stamina-regen", "burn-bonus", "poison-bonus", "chill-bonus", "pet-damage", "lifesteal", "accuracy", "crit",
            "crit-damage", "thorns", "star-power");

    private Modifiers() {
    }

    public static String describe(String key, double v) {
        return switch (key) {
            case "max-hp" -> "+" + n(v) + " к максимальному здоровью";
            case "start-armor" -> "+" + n(v) + " брони в начале боя";
            case "max-mana" -> "+" + n(v) + " к запасу маны";
            case "mana-regen" -> "+" + n(v) + " маны в секунду";
            case "max-stamina" -> "+" + n(v) + " к запасу выносливости";
            case "stamina-regen" -> "+" + n(v) + " выносливости в секунду";
            case "burn-bonus" -> "+" + n(v) + " к каждому наложению Ожога";
            case "poison-bonus" -> "+" + n(v) + " к каждому наложению Яда";
            case "chill-bonus" -> "+" + n(v) + " к каждому наложению Холода";
            case "pet-damage" -> "питомцы наносят +" + pct(v) + " урона";
            case "lifesteal" -> "+" + n(v) + " Вампиризма в начале боя";
            case "accuracy" -> "+" + pct(v) + " точности";
            case "crit" -> "+" + pct(v) + " шанса крита";
            case "crit-damage" -> "криты сильнее на " + pct(v);
            case "thorns" -> "+" + n(v) + " Шипов в начале боя";
            case "star-power" -> "бонусы звёздных клеток сильнее на " + pct(v);
            default -> key + " " + n(v);
        };
    }

    private static String n(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v).replace('.', ',');
    }

    private static String pct(double v) {
        return Math.round(v * 100) + "%";
    }
}
