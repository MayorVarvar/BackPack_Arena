package dev.backpackarena.core;

import static dev.backpackarena.core.run.RunState.Outcome.DRAW;
import static dev.backpackarena.core.run.RunState.Outcome.LOSS;
import static dev.backpackarena.core.run.RunState.Outcome.WIN;
import static org.junit.jupiter.api.Assertions.*;

import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.run.Fishing;
import dev.backpackarena.core.run.RunState;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class FishingTest {
    private final Random highRolls = new Random(7) {
        @Override public int nextInt(int bound) {
            return bound == 100 ? 99 : super.nextInt(bound);
        }
    };
    private final RunState run = new RunState("Рыбак", TestContent.get().hero("bastion"), TestContent.get(), highRolls);
    private final BackpackGrid grid = run.grid();

    FishingTest() {
        List.copyOf(grid.items()).forEach(grid::remove);
    }

    private void place(String id, int x, int y) {
        assertEquals(BackpackGrid.Result.OK, grid.place(run.newInstance(run.content().item(id)), x, y));
    }

    @Test
    void trainingAndShopDoNotGenerateFreeLoot() {
        run.shop().offerFishingKit();
        var offers = run.shop().offers();
        assertEquals("river_rod", offers.getLast().item().id());
        assertEquals("apple", offers.get(offers.size() - 2).item().id());
        run.shop().buy(offers.size() - 1);
        assertNull(run.finishRound(WIN), "удочка в хранилище не ловит");
        assertEquals(1, run.storage().size());
        for (int i = 0; i < 200; i++) {
            run.shop().roll(true);
            for (var offer : run.shop().offers()) assertTrue(offer.item().inShop());
        }
        assertEquals(1, run.storage().size());
    }

    @Test
    void missesGuaranteeThirdCastAndResetOnSuccess() {
        place("river_rod", 0, 0);
        assertNull(run.finishRound(LOSS).catchItem());
        assertEquals(75, run.finishRound(DRAW).chance());
        var result = run.finishRound(WIN);
        assertEquals(100, result.chance());
        assertEquals("storm_eel", result.catchItem().id());
        assertEquals(1, run.storage().size());
        assertEquals(50, run.fishing().prepare(grid).chance());
    }

    @Test
    void bestRodOnlyAndFoodIsNotConsumed() {
        place("river_rod", 0, 0);
        place("apple", 1, 0);
        assertEquals(75, run.fishing().prepare(grid).chance());
        place("bread", 1, 1);
        place("tide_rod", 2, 0);
        assertEquals(new Fishing.Cast(100, false), run.fishing().prepare(grid));
        place("amber_trout", 3, 0);
        assertEquals(new Fishing.Cast(100, true), run.fishing().prepare(grid));
        run.finishRound(LOSS);
        assertEquals(5, grid.items().size());
        assertEquals(1, run.storage().size());
    }

    @Test
    void craftingDoesNotRetroactivelyUpgradeCast() {
        place("river_rod", 0, 0);
        place("iron_ingot", 1, 0);
        place("frost_cod", 2, 0);
        place("bread", 3, 0);
        var cast = run.fishing().prepare(grid);
        var crafted = CraftingEngine.craftAll(run);
        assertEquals(List.of("fisher_soup", "tide_rod"),
                crafted.stream().map(i -> i.def().id()).sorted().toList());
        assertTrue(run.fishing().prepare(grid).upgraded());
        assertEquals(50, run.finishRound(WIN, cast).chance());
    }

    @Test
    void noFishingAtEndOfRun() {
        place("tide_rod", 0, 0);
        place("apple", 1, 0);
        while (run.lives() > 1) run.finishRound(LOSS);
        int before = run.storage().size();
        assertNull(run.finishRound(LOSS));
        assertEquals(before, run.storage().size());
    }

    @Test
    void fullStorageFallsBackToBackpack() {
        place("tide_rod", 0, 0);
        place("apple", 1, 0);
        while (run.hasStorageSpace()) run.addToStorage(run.newInstance(run.content().item("bread")));
        assertTrue(run.finishRound(WIN).autoPlaced());
        assertTrue(grid.items().stream().anyMatch(p -> p.item().def().id().equals("storm_eel")));
    }
}
