package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.quest.QuestBook;
import dev.backpackarena.core.quest.QuestConfig;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Квесты: задания дня, испытания, уровни сезона, жетоны и уровни даров, хранение. */
class QuestTest {

    private static final String DAY = "2026-10-31";
    private final QuestConfig cfg = TestContent.get().quests();

    @Test
    void configLoaded() {
        assertTrue(cfg.daily().size() >= cfg.tasksPerDay());
        assertTrue(cfg.season().levels().size() <= 27, "экран «Сезон» показывает 27 уровней");
        assertTrue(cfg.challenges().size() <= 18, "экран «Квесты» показывает 18 испытаний");
        int tokens = cfg.challenges().stream().mapToInt(d -> d.reward().giftTokens()).sum();
        assertTrue(tokens >= 10, "испытания дают жетоны даров: " + tokens);
        // дары выключены — вместо испытания «выбрать дар» испытание «добыть артефакты киркой»
        assertTrue(cfg.challenges().stream().anyMatch(d -> d.event() == QuestConfig.Event.DIG_ARTIFACT));
        assertTrue(cfg.challenges().stream().anyMatch(d -> d.event() == QuestConfig.Event.PICK_RELIC));
    }

    @Test
    void dailyTasksStableForDayAndDifferentNextDay() {
        QuestBook a = new QuestBook();
        a.rollDay(cfg, DAY, 42);
        List<String> first = a.tasks();
        assertEquals(cfg.tasksPerDay(), first.size());
        a.rollDay(cfg, DAY, 42);
        assertEquals(first, a.tasks(), "в течение дня задания не меняются");
        boolean changed = false;
        for (int d = 1; d <= 9 && !changed; d++) {
            a.rollDay(cfg, "2026-11-0" + d, 42);
            changed = !a.tasks().equals(first);
        }
        assertTrue(changed, "в другие дни набор заданий меняется");
    }

    @Test
    void taskClaimOnlyWhenDoneAndOnce() {
        QuestBook b = new QuestBook();
        b.rollDay(cfg, DAY, 7);
        QuestConfig.QuestDef d = cfg.dailyDef(b.tasks().get(0));
        assertEquals(QuestBook.Result.NOT_READY, b.claimTask(cfg, d.id(), DAY, 7).result());
        b.record(cfg, d.event(), d.target() + 5, DAY, 7);
        assertEquals(d.target(), b.progress(d.id()), "прогресс не выше цели");
        int xp = b.seasonXp();
        QuestBook.Claim c = b.claimTask(cfg, d.id(), DAY, 7);
        assertEquals(QuestBook.Result.OK, c.result());
        assertEquals(xp + d.reward().seasonXp(), b.seasonXp(), "опыт сезона из награды начисляется сразу");
        assertEquals(QuestBook.Result.ALREADY_CLAIMED, b.claimTask(cfg, d.id(), DAY, 7).result());
    }

    @Test
    void matchGivesSeasonXpAndLevelsClaimable() {
        QuestBook b = new QuestBook();
        for (int i = 0; i < 20; i++) {
            b.recordMatch(cfg, 5, false, 10, 8, 1, DAY, 1);
        }
        int expected = 20 * (cfg.season().matchXp() + 5 * cfg.season().winXp());
        assertEquals(expected, b.seasonXp());
        int level = cfg.season().level(b.seasonXp());
        assertTrue(level >= 1);
        assertEquals(QuestBook.Result.OK, b.claimLevel(cfg, 1).result());
        assertEquals(QuestBook.Result.ALREADY_CLAIMED, b.claimLevel(cfg, 1).result());
        assertEquals(QuestBook.Result.NOT_READY, b.claimLevel(cfg, level + 1).result());
    }

    @Test
    void pickedGiftsAndRelicsCountInChallenges() {
        QuestBook b = new QuestBook();
        b.recordMatch(cfg, 2, false, 5, 3, 0, 1, 1, DAY, 4);
        for (QuestConfig.QuestDef d : cfg.challenges()) {
            if (d.event() == QuestConfig.Event.PICK_GIFT || d.event() == QuestConfig.Event.PICK_RELIC) {
                assertEquals(1, b.challengeProgress(d.id()), d.id());
            }
        }
    }

    @Test
    void challengesGiveTokensThatUpgradeGifts() {
        QuestBook b = new QuestBook();
        b.rollDay(cfg, DAY, 3);
        assertEquals(0, b.giftTokens(cfg));
        GiftDef gift = TestContent.get().gifts().list().get(0);
        assertEquals(1, b.giftLevel(cfg, gift.id()), "с начала сезона дар 1-го уровня");
        assertEquals(QuestBook.Result.NOT_READY, b.upgradeGift(cfg, gift), "без жетонов не улучшить");

        int total = 0;
        for (QuestConfig.QuestDef d : cfg.challenges()) {
            b.record(cfg, d.event(), d.target(), DAY, 3);
            assertEquals(QuestBook.Result.OK, b.claimChallenge(cfg, d.id()).result(), d.id());
            total += d.reward().giftTokens();
            assertEquals(total, b.giftTokens(cfg), "жетоны копятся: " + d.id());
        }
        for (int l = 1; l < gift.maxLevel(); l++) {
            assertEquals(QuestBook.Result.OK, b.upgradeGift(cfg, gift));
            assertEquals(l + 1, b.giftLevel(cfg, gift.id()));
        }
        assertEquals(QuestBook.Result.ALREADY_CLAIMED, b.upgradeGift(cfg, gift), "выше максимума нельзя");
        assertEquals(total - (gift.maxLevel() - 1) * QuestBook.GIFT_UPGRADE_COST, b.giftTokens(cfg));
        assertEquals(gift.maxLevel(), b.giftLevels(cfg).get(gift.id()));
        assertEquals(QuestBook.Result.UNKNOWN, b.upgradeGift(cfg, null));
    }

    @Test
    void encodeRoundTripAndSeasonReset() {
        QuestBook b = new QuestBook();
        b.recordMatch(cfg, 3, true, 12, 10, 2, 1, 0, DAY, 9);
        b.claimLevel(cfg, 1);
        QuestConfig.QuestDef first = cfg.challenges().get(0);
        b.record(cfg, first.event(), first.target(), DAY, 9);
        b.claimChallenge(cfg, first.id());
        GiftDef gift = TestContent.get().gifts().list().get(1);
        if (b.giftTokens(cfg) > 0) {
            assertEquals(QuestBook.Result.OK, b.upgradeGift(cfg, gift));
        }
        QuestBook c = QuestBook.decode(b.encode());
        assertEquals(b.encode(), c.encode());
        assertEquals(b.tasks(), c.tasks());
        assertEquals(b.giftTokens(cfg), c.giftTokens(cfg));
        assertEquals(b.giftLevel(cfg, gift.id()), c.giftLevel(cfg, gift.id()));
        // старые сохранения с полем дара прежнего формата читаются без ошибок
        assertEquals(0, QuestBook.decode("season=s1;gift=2;sxp=40").giftTokens(cfg));

        // другой сезон: опыт, испытания, жетоны и уровни даров обнуляются
        QuestConfig next = new QuestConfig(cfg.tasksPerDay(), cfg.daily(),
                new QuestConfig.Season("s2", "S2", "", cfg.season().xpPerLevel(), 10, 5, cfg.season().levels()),
                cfg.challenges());
        c.rollDay(next, DAY, 9);
        assertEquals(0, c.seasonXp());
        assertFalse(c.levelClaimed(1));
        assertEquals(0, c.giftTokens(next));
        assertEquals(1, c.giftLevel(next, gift.id()));
        assertTrue(c.giftLevels(next).isEmpty());
        assertNotEquals(b.encode(), c.encode());
    }
}
