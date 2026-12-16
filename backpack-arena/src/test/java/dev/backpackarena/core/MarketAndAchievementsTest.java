package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.meta.Achievements;
import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.meta.MetaWallet;
import dev.backpackarena.core.meta.Reward;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Магазин за самоцветы, товар дня (meta.yml: gem-shop) и достижения (achievements.yml). */
class MarketAndAchievementsTest {

    private final GameContent content = TestContent.get();
    private final MetaConfig meta = content.meta();

    @Test
    void gemShopSellsExistingChests() {
        MetaConfig.Market market = meta.market();
        assertEquals(Set.of("bronze", "silver", "gold"), market.gemChests().keySet());
        market.gemChests().forEach((id, price) -> {
            assertNotNull(meta.chest(id), id);
            assertTrue(price > 0, id);
        });
        assertTrue(market.coinsPerGem() > 0);
    }

    @Test
    void dailyDealIsOnePerDayAndDiscounted() {
        String day = "2026-11-03";
        MetaConfig.ShopOffer deal = meta.dailyDeal(day);
        assertNotNull(deal);
        assertEquals(deal, meta.dailyDeal(day), "товар дня один на весь день");
        int price = meta.dealPrice(deal);
        assertTrue(price < deal.price(), "со скидкой дешевле");

        MetaWallet w = new MetaWallet();
        w.addCoins(price * 3);
        Reward r = w.buyDeal(meta, day, new Random(1));
        assertNotNull(r);
        assertEquals(price * 3 - price + r.coins(), w.coins());
        assertTrue(w.dealTaken(day));
        assertNull(w.buyDeal(meta, day, new Random(1)), "второй раз за день нельзя");
        assertTrue(MetaWallet.decode(w.encode()).dealTaken(day), "покупка переживает сохранение");
        assertFalse(w.dealTaken("2026-11-04"));
    }

    @Test
    void dealNeedsCoins() {
        MetaWallet w = new MetaWallet();
        assertNull(w.buyDeal(meta, "2026-11-03", new Random(1)));
        assertFalse(w.dealTaken("2026-11-03"), "без покупки день не тратится");
    }

    @Test
    void achievementsHaveUniqueIdsAndCountProgress() {
        Achievements a = content.achievements();
        assertFalse(a.categories().isEmpty());
        Set<String> ids = new HashSet<>();
        a.all().forEach(d -> assertTrue(ids.add(d.id()), "повтор id " + d.id()));
        assertTrue(a.maxPoints() > 0);

        Map<Achievements.Stat, Integer> stats = new EnumMap<>(Achievements.Stat.class);
        stats.put(Achievements.Stat.MATCHES, 10);
        Set<String> claimed = new HashSet<>();
        assertEquals(2, a.ready(stats, claimed), "10 матчей: ступени на 1 и 10");
        claimed.add("matches_1");
        claimed.add("matches_10");
        assertEquals(0, a.ready(stats, claimed));
        assertEquals(a.get("matches_1").points() + a.get("matches_10").points(), Achievements.points(a, claimed));
        Achievements.Category journey = a.categories().stream().filter(c -> c.id().equals("journey")).findFirst()
                .orElseThrow();
        assertEquals(100 * 2 / journey.list().size(), Achievements.percent(journey, claimed));
    }

    @Test
    void unknownStatIsReported() {
        List<String> errors = new ArrayList<>();
        Achievements a = Achievements.parse(Map.of("categories", Map.of("x", Map.of("name", "X", "list",
                List.of(Map.of("id", "a", "name", "A", "stat", "NOPE", "target", 1, "points", 1, "coins", 1))))), errors);
        assertEquals(1, errors.size());
        assertTrue(a.all().isEmpty());
    }
}
