package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.meta.ArenaDef;
import dev.backpackarena.core.meta.Arenas;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.progression.Loadout;
import dev.backpackarena.core.run.RunState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Арены: пороги кубков, закрытые предметы в магазине и у бота, награды, иконки. */
class ArenaTest {

    private final GameContent content = TestContent.get();
    private final Arenas arenas = content.arenas();

    @Test
    void arenasAreSortedAndFirstIsFree() {
        List<ArenaDef> list = arenas.list();
        assertEquals(6, list.size(), "экран «Арены» рассчитан на 6 плиток");
        assertEquals(0, list.get(0).trophies());
        for (int i = 1; i < list.size(); i++) {
            assertTrue(list.get(i).trophies() > list.get(i - 1).trophies());
            assertTrue(list.get(i).rewardChest() != null, "за открытие арены — сундук: " + list.get(i).id());
        }
    }

    @Test
    void lockedShrinksWithTrophies() {
        Set<String> start = arenas.locked(0);
        assertTrue(start.contains("satchel") && start.contains("mace"));
        assertFalse(arenas.locked(30).contains("satchel"), "рынок открывается на 30 кубках");
        assertTrue(arenas.locked(399).contains("mace"));
        assertTrue(arenas.locked(400).isEmpty());
        assertEquals(0, arenas.current(29));
        assertEquals(1, arenas.current(30));
    }

    @Test
    void reachedListsEveryCrossedArenaOnce() {
        assertEquals(List.of("market"), arenas.reached(28, 32).stream().map(ArenaDef::id).toList());
        assertEquals(List.of("market", "wizard_shop"), arenas.reached(0, 80).stream().map(ArenaDef::id).toList());
        assertTrue(arenas.reached(30, 30).isEmpty());
    }

    @Test
    void shopNeverOffersLockedItems() {
        Set<String> locked = arenas.locked(0);
        for (HeroDef hero : content.heroes().values()) {
            for (long seed = 0; seed < 60; seed++) {
                RunState run = new RunState("t", hero, content, new Random(seed), new Loadout(1, Map.of(), 1, locked));
                for (int round = 0; round < 8 && !run.isFinished(); round++) {
                    for (Shop.Offer offer : run.shop().offers()) {
                        if (offer != null) {
                            assertFalse(locked.contains(offer.item().id()), "закрытый предмет в магазине: " + offer.item().id());
                        }
                    }
                    run.finishRound(RunState.Outcome.WIN);
                }
            }
        }
    }

    @Test
    void botOnFirstArenaUsesOnlyOpenItems() {
        Set<String> locked = arenas.locked(0);
        for (long seed = 0; seed < 30; seed++) {
            RunState bot = BotFactory.create(content, 9, seed, locked);
            for (PlacedPiece piece : bot.grid().items()) {
                ItemInstance inst = piece.item();
                assertFalse(locked.contains(inst.def().id()), "бот купил закрытый предмет " + inst.def().id());
            }
        }
    }

    @Test
    void craftedItemsOpenNoLaterThanTheirIngredients() {
        for (var recipe : content.recipes()) {
            ArenaDef result = arenas.arenaOf(recipe.result());
            int resultAt = result == null ? 0 : result.trophies();
            int ingredientsAt = 0;
            for (String id : recipe.ingredients()) {
                ArenaDef a = arenas.arenaOf(id);
                ingredientsAt = Math.max(ingredientsAt, a == null ? 0 : a.trophies());
            }
            assertTrue(resultAt <= ingredientsAt, recipe.result() + " открывается позже своих ингредиентов");
        }
    }

    @Test
    void everyArenaHasIcon() {
        for (ArenaDef a : arenas.list()) {
            Path icon = Path.of("resourcepack/assets/backpackarena/items/arena_" + a.id() + ".json");
            assertTrue(Files.exists(icon), "нет иконки " + icon);
        }
        assertTrue(Files.exists(Path.of("resourcepack/assets/backpackarena/items/tile_lock.json")));
    }
}
