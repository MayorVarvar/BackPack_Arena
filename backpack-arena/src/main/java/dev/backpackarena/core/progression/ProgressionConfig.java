package dev.backpackarena.core.progression;

import dev.backpackarena.core.model.Rarity;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Параметры progression.yml: уровни героев, улучшение предметов, открытия по уровню аккаунта. */
public record ProgressionConfig(List<HeroLevel> heroLevels, Upgrades upgrades, int banishLevel) {

    /**
     * Уровень героя.
     *
     * @param xpToNext опыт с этого уровня до следующего
     * @param bonus    прибавки к статам, действующие с этого уровня
     * @param mastery  с этого уровня работает стартовый эффект героя
     */
    public record HeroLevel(int level, int xpToNext, String text, Map<String, Double> bonus, boolean mastery) {
    }

    /**
     * @param cardCost         карточек за переход на уровень 2, 3, ... (индекс 0 — на уровень 2)
     * @param rarityMultiplier множитель цены по редкости
     */
    public record Upgrades(int maxLevel, double bonusPerLevel, List<Integer> cardCost,
                           EnumMap<Rarity, Double> rarityMultiplier) {

        /** Цена улучшения предмета с уровня {@code level} на следующий; -1 — уровень максимальный. */
        public int cost(Rarity rarity, int level) {
            if (level >= maxLevel || level < 1 || level - 1 >= cardCost.size()) return -1;
            double mult = rarityMultiplier.getOrDefault(rarity, 1.0);
            return (int) Math.ceil(cardCost.get(level - 1) * mult);
        }
    }

    public int maxHeroLevel() {
        return heroLevels.size();
    }

    /** Уровень героя по накопленному опыту (1..maxHeroLevel). */
    public int heroLevel(int xp) {
        int level = 1;
        int need = 0;
        for (HeroLevel l : heroLevels) {
            if (l.level() >= maxHeroLevel()) break;
            need += l.xpToNext();
            if (xp < need) break;
            level = l.level() + 1;
        }
        return level;
    }

    /** Суммарный опыт, нужный для уровня {@code level}. */
    public int xpForLevel(int level) {
        int sum = 0;
        for (HeroLevel l : heroLevels) {
            if (l.level() >= level) break;
            sum += l.xpToNext();
        }
        return sum;
    }

    /** Сумма бонусов всех уровней до {@code level} включительно. */
    public Map<String, Double> bonusesUpTo(int level) {
        Map<String, Double> sum = new LinkedHashMap<>();
        for (HeroLevel l : heroLevels) {
            if (l.level() <= level) {
                l.bonus().forEach((k, v) -> sum.merge(k, v, Double::sum));
            }
        }
        return sum;
    }

    public boolean masteryAt(int level) {
        for (HeroLevel l : heroLevels) {
            if (l.level() <= level && l.mastery()) return true;
        }
        return false;
    }

    public HeroLevel levelInfo(int level) {
        for (HeroLevel l : heroLevels) {
            if (l.level() == level) return l;
        }
        return null;
    }
}
