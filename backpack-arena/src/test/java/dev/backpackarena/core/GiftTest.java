package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.combat.CombatEvent;
import dev.backpackarena.core.combat.CombatResult;
import dev.backpackarena.core.combat.CombatSimulator;
import dev.backpackarena.core.combat.CombatText;
import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.GiftDef;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Дары сезона: выбор в начале матча, уровни из испытаний, действие в магазине и в бою. */
class GiftTest {

    private final GameContent content = TestContent.withGifts();

    private RunState run(String hero, long seed, Map<String, Integer> giftLevels) {
        return new RunState("t", content.hero(hero), content, new Random(seed),
                new Loadout(1, Map.of(), 1, Set.of(), giftLevels));
    }

    private GiftDef gift(String id) {
        GiftDef g = content.gifts().get(id);
        assertNotNull(g, "нет дара " + id);
        return g;
    }

    @Test
    void giftsSwitchedOffByDefault() {
        GameContent live = TestContent.get();
        assertFalse(live.gifts().enabled(), "дары выключены в gifts.yml");
        assertTrue(live.gifts().isEmpty());
        RunState r = new RunState("t", live.hero("elma"), live, new Random(1), new Loadout(1, Map.of(), 1));
        assertTrue(r.offerGifts().isEmpty(), "выключенные дары не предлагаются");
        assertNull(BotFactory.create(live, 4, 77, live.hero("elma")).gift(), "и боты без даров");
    }

    @Test
    void giftsLoadedWithThreeLevels() {
        assertTrue(content.gifts().list().size() >= 12, "даров: " + content.gifts().list().size());
        assertEquals(3, content.gifts().choices());
        for (GiftDef g : content.gifts().list()) {
            assertEquals(3, g.maxLevel(), g.id());
            for (int l = 1; l <= g.maxLevel(); l++) {
                assertFalse(g.level(l).describe().isEmpty(), g.id() + " ур. " + l + " без описания");
            }
        }
    }

    @Test
    void offerIsStableAndChoiceIsOnce() {
        RunState r = run("elma", 11, Map.of());
        List<GiftDef> offer = r.offerGifts();
        assertEquals(content.gifts().choices(), offer.size());
        Set<String> ids = new HashSet<>();
        offer.forEach(g -> ids.add(g.id()));
        assertEquals(offer.size(), ids.size(), "дары на выбор не повторяются");
        assertEquals(offer, r.offerGifts(), "повторный показ — те же дары");
        assertEquals(offer.get(1), r.chooseGift(1));
        assertEquals(1, r.giftsPicked());
        assertTrue(r.offerGifts().isEmpty(), "дар уже выбран");
        assertNull(r.chooseGift(0));
    }

    @Test
    void levelComesFromLoadoutAndIsCapped() {
        RunState a = run("bastion", 1, Map.of("iron_skin", 2));
        a.setGift(gift("iron_skin"));
        assertEquals(2, a.giftLevel());
        RunState b = run("bastion", 1, Map.of("iron_skin", 9));
        b.setGift(gift("iron_skin"));
        assertEquals(3, b.giftLevel(), "уровень не выше максимального");
        RunState c = run("bastion", 1, Map.of());
        c.setGift(gift("iron_skin"));
        assertEquals(1, c.giftLevel());
    }

    @Test
    void goldGiftPaysAtChoiceAndEveryRound() {
        int g2 = gift("golden_purse").level(2).shop().gold();
        assertTrue(g2 > 0);
        RunState plain = run("silva", 5, Map.of());
        RunState purse = run("silva", 5, Map.of("golden_purse", 2));
        purse.setGift(gift("golden_purse"));
        assertEquals(plain.gold() + g2, purse.gold(), "золото сразу при выборе");
        plain.finishRound(RunState.Outcome.WIN);
        purse.finishRound(RunState.Outcome.WIN);
        assertEquals(plain.gold() + 2 * g2, purse.gold(), "и в начале каждого раунда");
    }

    @Test
    void rerollGiftGivesFreeRerollsEachRound() {
        GiftDef map = gift("merchant_map");
        RunState r = run("bortnik", 7, Map.of());
        r.setGift(map);
        int free = map.level(1).shop().rerolls();
        assertEquals(free, r.shop().freeRerolls());
        int gold = r.gold();
        assertEquals(0, r.shop().nextRerollCost());
        assertEquals(Shop.Result.OK, r.shop().reroll());
        assertEquals(gold, r.gold(), "бесплатное обновление не тратит золото");
        assertEquals(free - 1, r.shop().freeRerolls());
        r.finishRound(RunState.Outcome.LOSS);
        assertEquals(free, r.shop().freeRerolls(), "в новом раунде снова");
    }

    @Test
    void supplyGiftBringsHeroItemEveryFewRounds() {
        GiftDef crate = gift("supply_crate");
        int every = crate.level(1).shop().itemEvery();
        assertTrue(every > 1);
        RunState r = run("silva", 3, Map.of());
        r.setGift(crate);
        ItemInstance first = r.giftItem();
        assertNotNull(first, "предмет сразу при выборе");
        assertTrue(first.def().availableFor("silva"), "дар приносит только предметы героя: " + first.def().id());
        for (int i = 1; i < every; i++) {
            r.finishRound(RunState.Outcome.WIN);
            assertNull(r.giftItem(), "раунд " + r.round());
        }
        r.finishRound(RunState.Outcome.WIN);
        assertNotNull(r.giftItem(), "снова через " + every + " раунда");
    }

    @Test
    void combatGiftsWorkInBattle() {
        RunState plain = run("bastion", 4, Map.of());
        RunState skin = run("bastion", 4, Map.of());
        skin.setGift(gift("iron_skin"));
        FighterSpec foe = new FighterSpec("foe", content.hero("silva"), List.of(), List.of());
        CombatResult a = CombatSimulator.simulate(FighterSpec.of(plain), foe, content.combat(), 3);
        CombatResult b = CombatSimulator.simulate(FighterSpec.of(skin), foe, content.combat(), 3);
        double armorA = firstState(a).s0().armor();
        double armorB = firstState(b).s0().armor();
        assertTrue(armorB >= armorA + 10 - 1e-9, "броня дара в начале боя: " + armorA + " → " + armorB);
        assertTrue(b.events().stream().anyMatch(e -> e.type() == CombatEvent.Type.START && e.side() == 0
                && e.note().contains(CombatText.ARMOR)), "сводка начала боя показывает броню");

        RunState root = run("bastion", 4, Map.of("life_root", 3));
        root.setGift(gift("life_root"));
        double base = FighterSpec.of(plain).bonuses().getOrDefault("max-hp", 0.0);
        assertEquals(base + 20, FighterSpec.of(root).bonuses().get("max-hp"), 1e-9, "дар ур. 3 даёт +20 здоровья");
        CombatResult c = CombatSimulator.simulate(FighterSpec.of(root), foe, content.combat(), 3);
        assertTrue(c.maxHp()[0] > a.maxHp()[0], "максимум здоровья с даром выше");
    }

    @Test
    void botsAlsoGetGifts() {
        RunState bot = BotFactory.create(content, 4, 77, content.hero("elma"));
        assertNotNull(bot.gift());
    }

    private static CombatEvent firstState(CombatResult r) {
        return r.events().stream().filter(e -> e.type() == CombatEvent.Type.STATE).findFirst().orElseThrow();
    }
}
