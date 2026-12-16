package dev.backpackarena.core.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Сезонный дар (gifts.yml): в начале матча игрок выбирает один дар из нескольких, дар действует весь
 * матч. Сила дара — его уровень: уровни поднимаются жетонами за испытания сезона (меню «Дары»).
 *
 * @param levels уровни 1..N по порядку
 */
public record GiftDef(String id, String name, String material, List<Level> levels) {

    public GiftDef {
        levels = List.copyOf(levels);
    }

    /**
     * Что дар делает «при входе в магазин» (в начале каждого раунда, и сразу при выборе).
     *
     * @param gold       золото
     * @param rerolls    бесплатные обновления магазина
     * @param sale       прибавка к шансу скидки (доля)
     * @param itemEvery  раз в столько раундов — случайный предмет героя редкости {@code itemRarity}
     */
    public record Shop(int gold, int rerolls, double sale, int itemEvery, Rarity itemRarity) {

        public static final Shop NONE = new Shop(0, 0, 0, 0, Rarity.COMMON);

        public boolean any() {
            return gold > 0 || rerolls > 0 || sale > 0 || itemEvery > 0;
        }
    }

    /**
     * @param effects   эффекты в бою: START, TIMER и ON_ATTACKED (без оружия ON_HIT не срабатывает)
     * @param modifiers те же ключи, что у реликвий (max-hp, crit, …)
     */
    public record Level(List<EffectDef> effects, Map<String, Double> modifiers, Shop shop) {

        public Level {
            effects = List.copyOf(effects);
            modifiers = Map.copyOf(modifiers);
        }

        /** Строки описания для подсказок: «В бою: …», «В магазине: …». */
        public List<String> describe() {
            List<String> out = new ArrayList<>();
            for (EffectDef e : effects) {
                out.add(e.describe());
            }
            modifiers.forEach((k, v) -> out.add(Modifiers.describe(k, v)));
            if (shop.gold() > 0) {
                out.add("В магазине: +" + shop.gold() + " зол. каждый раунд");
            }
            if (shop.rerolls() > 0) {
                out.add("В магазине: бесплатных обновлений " + shop.rerolls() + " за раунд");
            }
            if (shop.sale() > 0) {
                out.add("В магазине: шанс скидки +" + Math.round(shop.sale() * 100) + "%");
            }
            if (shop.itemEvery() > 0) {
                out.add("В магазине: " + (shop.itemEvery() == 1 ? "каждый раунд" : "раз в " + shop.itemEvery() + " раунда")
                        + " — случайный предмет (" + shop.itemRarity().displayName().toLowerCase(Locale.ROOT) + ")");
            }
            return out;
        }
    }

    public int maxLevel() {
        return levels.size();
    }

    /** Уровень {@code n} (1..maxLevel, вне диапазона — ближайший). */
    public Level level(int n) {
        return levels.get(Math.max(1, Math.min(levels.size(), n)) - 1);
    }
}
