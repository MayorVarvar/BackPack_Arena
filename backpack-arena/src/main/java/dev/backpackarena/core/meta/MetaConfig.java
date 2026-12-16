package dev.backpackarena.core.meta;

import java.util.List;
import java.util.Map;
import java.util.Random;

/** Параметры meta.yml: награды за матч, сундуки, путь побед, ежедневные трофеи, магазин за монеты. */
public record MetaConfig(int coinsPerMatch, int coinsPerWin, int trophiesPerWin, int trophiesFullRun,
                         Map<String, ChestDef> chests, double freeChestHours, List<WinStep> winRoad,
                         List<DailyStage> daily, Map<String, ShopOffer> shop, Market market) {

    /**
     * Магазин за самоцветы: сундуки (id → цена), обмен самоцвета на монеты и скидка «предложения дня»
     * на один товар магазина за монеты, который меняется раз в сутки.
     */
    public record Market(Map<String, Integer> gemChests, int coinsPerGem, double dailyDiscount) {

        public static final Market NONE = new Market(Map.of(), 0, 0);
    }

    /** Товар дня: детерминированно по дате, один и тот же у всех игроков. */
    public ShopOffer dailyDeal(String today) {
        if (shop.isEmpty() || market.dailyDiscount() <= 0) return null;
        List<ShopOffer> list = List.copyOf(shop.values());
        return list.get(Math.floorMod(today.hashCode(), list.size()));
    }

    /** Цена товара дня со скидкой (не меньше 1). */
    public int dealPrice(ShopOffer offer) {
        return Math.max(1, (int) Math.round(offer.price() * (1 - market.dailyDiscount())));
    }

    /** Содержимое сундука или лутбокса: диапазоны монет и карточек, шанс самоцветов. */
    public record ChestDef(String id, String name, int minCoins, int maxCoins, int minCards, int maxCards,
                           double gemChance, int gems) {

        public Reward roll(Random rng) {
            int coins = minCoins + rng.nextInt(Math.max(1, maxCoins - minCoins + 1));
            int cards = minCards + rng.nextInt(Math.max(1, maxCards - minCards + 1));
            return new Reward(coins, cards, rng.nextDouble() < gemChance ? gems : 0);
        }
    }

    /** Этап пути побед: сундук на {@code wins}-й победе в бою. */
    public record WinStep(int wins, String chest) {
    }

    /** Этап ежедневных трофеев: самоцветы или сундук за {@code trophies} кубков за день. */
    public record DailyStage(int trophies, int gems, String chest) {
    }

    /** Товар магазина: пачка карточек или лутбокс. */
    public record ShopOffer(String id, String name, int price, int cards, ChestDef lootbox) {
    }

    /** Длина пути побед — номер последнего этапа. */
    public int winCycle() {
        return winRoad.isEmpty() ? 0 : winRoad.get(winRoad.size() - 1).wins();
    }

    public ChestDef chest(String id) {
        return chests.get(id);
    }
}
