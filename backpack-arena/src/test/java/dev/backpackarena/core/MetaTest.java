package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.meta.MetaConfig;
import dev.backpackarena.core.meta.MetaWallet;
import dev.backpackarena.core.meta.Reward;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Экономика вне матча: монеты, кубки, путь побед, ежедневные трофеи, сундуки, магазин. */
class MetaTest {

    private final MetaConfig meta = TestContent.get().meta();

    @Test
    void onlyRatedMatchesAwardTrophiesWhileBothModesPayCoinsAndAdvanceTheWinRoad() {
        MetaWallet wallet = new MetaWallet();
        String day = "2026-11-28";
        assertEquals(List.of("bronze"), wallet.recordMatch(meta, 5, true, day, false));
        assertEquals(0, wallet.trophies());
        assertEquals(0, wallet.dailyTrophies(day));
        int coins = wallet.coins();

        assertEquals(List.of("silver"), wallet.recordMatch(meta, 5, true, day, true));
        assertEquals(5 * meta.trophiesPerWin() + meta.trophiesFullRun(), wallet.trophies());
        assertEquals(wallet.trophies(), wallet.dailyTrophies(day));
        assertEquals(2 * coins, wallet.coins());
    }

    @Test
    void winRoadGivesBronzeSilverGoldAndRestarts() {
        MetaWallet w = new MetaWallet();
        assertEquals(List.of("bronze"), w.recordMatch(meta, 5, false, "2026-10-31"));
        assertEquals(List.of("silver"), w.recordMatch(meta, 5, false, "2026-10-31"));
        assertEquals(List.of("gold"), w.recordMatch(meta, 5, false, "2026-10-31"));
        assertEquals(0, w.winProgress(), "после золотого путь начинается заново");
        assertEquals(1, w.chestCount("bronze"));
        assertEquals(1, w.chestCount("gold"));
        // монеты и кубки за три матча по 5 побед
        assertEquals(3 * (meta.coinsPerMatch() + 5 * meta.coinsPerWin()), w.coins());
        assertEquals(3 * 5 * meta.trophiesPerWin(), w.trophies());
    }

    @Test
    void dailyTrophyStagesClaimOnceAndResetNextDay() {
        MetaWallet w = new MetaWallet();
        String day = "2026-10-31";
        assertEquals(MetaWallet.Result.OK, w.claimDaily(meta, 0, day), "этап 0 кубков доступен сразу");
        assertEquals(MetaWallet.Result.ALREADY_CLAIMED, w.claimDaily(meta, 0, day));
        assertEquals(MetaWallet.Result.NOT_READY, w.claimDaily(meta, 1, day));
        w.recordMatch(meta, 6, false, day);       // 12 кубков
        assertEquals(12, w.dailyTrophies(day));
        assertEquals(MetaWallet.Result.OK, w.claimDaily(meta, 1, day));
        assertEquals(1, w.chestCount("daily_bronze"));
        // новый день — кубки и этапы обнуляются
        assertEquals(0, w.dailyTrophies("2026-11-01"));
        assertFalse(w.dailyClaimed(0));
    }

    @Test
    void freeChestEveryThreeHours() {
        MetaWallet w = new MetaWallet();
        long now = 1_000_000L;
        Reward r = w.claimFree(meta, now, new Random(1));
        assertNotNull(r);
        assertTrue(r.coins() > 0 && r.cards() > 0);
        assertNull(w.claimFree(meta, now + 60_000, new Random(1)), "раньше 3 часов нельзя");
        assertNotNull(w.claimFree(meta, now + 3 * 3_600_000L, new Random(1)));
    }

    @Test
    void shopSpendsCoinsAndNeverGoesNegative() {
        MetaWallet w = new MetaWallet();
        MetaConfig.ShopOffer cards = meta.shop().get("cards_small");
        assertNull(w.buy(cards, new Random(1)), "без монет купить нельзя");
        w.recordMatch(meta, 10, true, "2026-10-31");
        w.recordMatch(meta, 10, true, "2026-10-31");   // 2 × 70 монет — хватает на пачку за 100
        int coins = w.coins();
        Reward r = w.buy(cards, new Random(1));
        assertEquals(cards.cards(), r.cards());
        assertEquals(coins - cards.price(), w.coins());
        assertTrue(w.coins() >= 0);
    }

    @Test
    void walletRoundTrips() {
        MetaWallet w = new MetaWallet();
        w.recordMatch(meta, 5, true, "2026-10-31");
        w.claimDaily(meta, 0, "2026-10-31");
        MetaWallet back = MetaWallet.decode(w.encode());
        assertEquals(w.encode(), back.encode());
        assertEquals(1, back.chestCount("bronze"));
    }
}
