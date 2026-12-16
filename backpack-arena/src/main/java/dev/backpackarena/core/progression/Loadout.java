package dev.backpackarena.core.progression;

import java.util.Map;
import java.util.Set;

/**
 * Прогресс игрока, с которым он входит в матч: уровень героя, уровни предметов, уровень аккаунта,
 * предметы ещё не открытых арен ({@code locked}), уровни даров сезона и уровни артефактов.
 * Снимок неизменяем — улучшения во время матча не влияют на идущий забег.
 *
 * @param relicLevels уровни артефактов (0 или нет ключа — не найден киркой); null — все артефакты
 *                    доступны с уровнем 1 (тесты, боты)
 */
public record Loadout(int heroLevel, Map<String, Integer> itemLevels, int accountLevel, Set<String> locked,
                      Map<String, Integer> giftLevels, Map<String, Integer> relicLevels) {

    /** Без прогресса и без закрытых предметов: тесты и проверка баланса. */
    public static final Loadout NONE = new Loadout(1, Map.of(), 1, Set.of(), Map.of());

    public Loadout {
        itemLevels = Map.copyOf(itemLevels);
        locked = Set.copyOf(locked);
        giftLevels = Map.copyOf(giftLevels);
        relicLevels = relicLevels == null ? null : Map.copyOf(relicLevels);
    }

    public Loadout(int heroLevel, Map<String, Integer> itemLevels, int accountLevel, Set<String> locked,
                   Map<String, Integer> giftLevels) {
        this(heroLevel, itemLevels, accountLevel, locked, giftLevels, null);
    }

    public Loadout(int heroLevel, Map<String, Integer> itemLevels, int accountLevel, Set<String> locked) {
        this(heroLevel, itemLevels, accountLevel, locked, Map.of());
    }

    public Loadout(int heroLevel, Map<String, Integer> itemLevels, int accountLevel) {
        this(heroLevel, itemLevels, accountLevel, Set.of());
    }

    /** Предмет открыт аренами (закрытые не попадают в магазин и выбор уникального). */
    public boolean unlocked(String itemId) {
        return !locked.contains(itemId);
    }

    public int itemLevel(String itemId) {
        return Math.max(1, itemLevels.getOrDefault(itemId, 1));
    }

    /** Артефакт можно получить в матче: найден киркой или стартовый. */
    public boolean relicFound(String relicId) {
        return relicLevels == null || relicLevels.getOrDefault(relicId, 0) > 0;
    }

    /** Уровень артефакта (не меньше 1). */
    public int relicLevel(String relicId) {
        return relicLevels == null ? 1 : Math.max(1, relicLevels.getOrDefault(relicId, 1));
    }

    /** Уровень дара сезона (1, если не улучшался). */
    public int giftLevel(String giftId) {
        return Math.max(1, giftLevels.getOrDefault(giftId, 1));
    }
}
