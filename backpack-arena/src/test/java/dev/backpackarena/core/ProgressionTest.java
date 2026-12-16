package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.progression.ProgressionConfig;
import dev.backpackarena.core.run.RunState;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Уровни героев, улучшения предметов, камень изгнания и выбор уникального предмета. */
class ProgressionTest {

    private final GameContent content = TestContent.get();
    private final ProgressionConfig prog = content.progression();

    @Test
    void heroLevelsFollowXpTable() {
        assertEquals(10, prog.maxHeroLevel());
        assertEquals(1, prog.heroLevel(0));
        assertEquals(1, prog.heroLevel(99));
        assertEquals(2, prog.heroLevel(100));
        assertEquals(3, prog.heroLevel(300));
        assertEquals(9, prog.heroLevel(6199));
        assertEquals(10, prog.heroLevel(6200));
        assertEquals(10, prog.heroLevel(1_000_000));
        assertEquals(6200, prog.xpForLevel(10));
    }

    @Test
    void heroLevelBonusesApplyToRun() {
        Map<String, Double> b = prog.bonusesUpTo(5);
        assertEquals(10, b.get("max-hp"));
        assertEquals(1, b.get("lives"));
        assertEquals(0.05, b.get("stamina-regen"), 1e-9);

        var hero = content.hero("bastion");
        RunState base = new RunState("t", hero, content, new Random(1));
        RunState leveled = new RunState("t", hero, content, new Random(1), new Loadout(9, Map.of(), 1));
        assertEquals(base.lives() + 1, leveled.lives());
        assertEquals(hero.saleChance() + 0.05, leveled.saleChance(), 1e-9);
        assertEquals(0.1, leveled.heroBonus("stamina-regen"), 1e-9);

        assertTrue(FighterSpec.of(new RunState("t", hero, content, new Random(1), new Loadout(9, Map.of(), 1)))
                .startEffects().isEmpty(), "мастерство только с 10 уровня");
        FighterSpec master = FighterSpec.of(new RunState("t", hero, content, new Random(1), new Loadout(10, Map.of(), 1)));
        assertEquals(hero.mastery(), master.startEffects());
        assertEquals(10, master.relicMod("max-hp"));
    }

    @Test
    void itemLevelsScaleDamageAndEffects() {
        ItemDef sword = content.item("iron_sword");
        RunState run = new RunState("t", content.hero("bastion"), content, new Random(1),
                new Loadout(1, Map.of("iron_sword", 5), 1));
        ItemInstance inst = run.newInstance(sword);
        assertEquals(5, inst.level());
        ItemDef eff = run.effective(inst);
        assertEquals(sword.weapon().maxDamage() * 1.4, eff.weapon().maxDamage(), 1e-9);
        assertEquals(sword.weapon().cooldown(), eff.weapon().cooldown());
        assertEquals(sword.price(), eff.price());
        assertEquals(1, run.newInstance(content.item("wooden_sword")).level());
    }

    @Test
    void upgradeCostsByRarityAndCap() {
        ProgressionConfig.Upgrades up = prog.upgrades();
        assertEquals(5, up.cost(Rarity.COMMON, 1));
        assertEquals(8, up.cost(Rarity.RARE, 1));
        assertEquals(160, up.cost(Rarity.MYTHIC, 4));
        assertEquals(-1, up.cost(Rarity.COMMON, up.maxLevel()));
    }

    @Test
    void shopNeverSellsUniques() {
        RunState run = new RunState("t", content.hero("silva"), content, new Random(5));
        for (int i = 0; i < 12; i++) {
            run.finishRound(RunState.Outcome.DRAW);
        }
        for (int i = 0; i < 300; i++) {
            run.shop().roll(true);
            for (Shop.Offer o : run.shop().offers()) {
                assertTrue(o == null || o.item().rarity() != Rarity.UNIQUE, "уникальный предмет в магазине");
            }
        }
    }

    @Test
    void banishNeedsAccountLevelAndRemovesItem() {
        RunState locked = new RunState("t", content.hero("bastion"), content, new Random(2));
        assertEquals(Shop.Result.LOCKED, locked.shop().banish(0));

        RunState run = new RunState("t", content.hero("bastion"), content, new Random(2),
                new Loadout(1, Map.of(), prog.banishLevel()));
        run.addGold(100);
        int gold = run.gold();
        String banished = run.shop().offers().get(0).item().id();
        assertEquals(Shop.Result.OK, run.shop().banish(0));
        assertEquals(gold - 1, run.gold());
        assertEquals(2, run.nextBanishCost());
        assertTrue(run.banished().contains(banished));
        for (int i = 0; i < 300; i++) {
            run.shop().roll(true);
            for (Shop.Offer o : run.shop().offers()) {
                assertTrue(o == null || !o.item().id().equals(banished), "изгнанный предмет вернулся");
            }
        }
    }

    @Test
    void uniqueChoiceOnceWithSingleReroll() {
        var hero = content.hero("elma");
        RunState run = new RunState("t", hero, content, new Random(4));
        while (run.round() < content.economy().uniqueRound()) {
            assertFalse(run.isUniqueRound());
            run.finishRound(RunState.Outcome.DRAW);
        }
        assertTrue(run.isUniqueRound());
        List<ItemDef> choices = run.offerUniques();
        assertEquals(2, choices.size());
        assertNotEquals(choices.get(0), choices.get(1));
        for (ItemDef d : choices) {
            assertEquals(Rarity.UNIQUE, d.rarity());
            assertTrue(d.availableFor(hero.id()));
        }
        assertFalse(run.isUniqueRound(), "выбор предлагается один раз");

        run.addGold(50);
        int gold = run.gold();
        assertEquals(Shop.Result.OK, run.rerollUniques());
        assertEquals(gold - content.economy().uniqueRerollCost(), run.gold());
        assertEquals(Shop.Result.ALREADY_USED, run.rerollUniques());

        ItemDef picked = run.uniqueChoices().get(1);
        ItemInstance inst = run.chooseUnique(1);
        assertNotNull(inst);
        assertEquals(picked, inst.def());
        assertTrue(run.storage().contains(inst));
        assertTrue(run.uniqueChoices().isEmpty());
    }
}
