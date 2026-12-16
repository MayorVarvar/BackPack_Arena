package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.bot.BotFactory;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.economy.Shop;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.HeroDef;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.model.Rarity;
import dev.backpackarena.core.model.RecipeDef;
import dev.backpackarena.core.run.RunState;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** У каждого героя свои предметы, реликвии и рецепты: чужое не продаётся, не выпадает и не собирается. */
class HeroPoolTest {

    private final GameContent content = TestContent.get();

    @Test
    void everyHeroHasOwnItemsRelicsAndRecipes() {
        for (HeroDef h : content.heroes().values()) {
            long items = content.allItems().stream().filter(d -> h.id().equals(d.hero())).count();
            assertTrue(items >= 15, h.id() + ": своих предметов " + items);
            long relics = content.relics().values().stream().filter(r -> h.id().equals(r.hero())).count();
            assertTrue(relics >= 3, h.id() + ": своих реликвий " + relics);
            RunState run = new RunState("t", h, content, new Random(1));
            long own = run.recipes().stream().filter(r -> h.id().equals(content.item(r.result()).hero())).count();
            assertTrue(own >= 1, h.id() + ": своих рецептов " + own);
        }
    }

    @Test
    void shopOffersOnlyOwnAndCommonItems() {
        for (HeroDef h : content.heroes().values()) {
            for (long seed = 0; seed < 12; seed++) {
                RunState run = new RunState("t", h, content, new Random(seed));
                for (int i = 0; i < 12; i++) {
                    for (Shop.Offer o : run.shop().offers()) {
                        if (o != null) {
                            assertTrue(o.item().availableFor(h.id()), h.id() + " видит в магазине " + o.item().id());
                        }
                    }
                    run.addGold(100);
                    run.shop().reroll();
                    if (i % 3 == 2) {
                        run.finishRound(RunState.Outcome.WIN);
                    }
                }
                for (Rarity r : Rarity.values()) {
                    ItemDef def = run.shop().randomItem(r, new Random(seed));
                    assertTrue(def == null || def.availableFor(h.id()), h.id() + " получает " + def);
                }
            }
        }
    }

    @Test
    void uniqueChoicesAndStartingKitBelongToHero() {
        for (HeroDef h : content.heroes().values()) {
            RunState run = new RunState("t", h, content, new Random(5));
            for (PlacedPiece p : run.grid().items()) {
                assertTrue(p.item().def().availableFor(h.id()), h.id() + " начинает с " + p.item().def().id());
            }
            for (ItemDef u : run.offerUniques()) {
                assertTrue(u.availableFor(h.id()), h.id() + " выбирает уникальный " + u.id());
            }
        }
    }

    @Test
    void botsCarryOnlyTheirHeroItems() {
        for (HeroDef h : content.heroes().values()) {
            for (int round = 1; round <= 12; round += 2) {
                for (long seed = 0; seed < 4; seed++) {
                    RunState bot = BotFactory.create(content, round, seed * 31 + round, h);
                    for (PlacedPiece p : bot.grid().items()) {
                        assertTrue(p.item().def().availableFor(h.id()), "бот " + h.id() + ": " + p.item().def().id());
                    }
                    for (ItemInstance s : bot.storage()) {
                        assertTrue(s.def().availableFor(h.id()), "бот " + h.id() + ": " + s.def().id());
                    }
                }
            }
        }
    }

    @Test
    void recipesNeverCraftForeignItems() {
        for (RecipeDef r : content.recipes()) {
            ItemDef result = content.item(r.result());
            for (String ing : r.ingredients()) {
                ItemDef d = content.item(ing);
                assertTrue(d.hero() == null || d.hero().equals(result.hero()),
                        r.id() + ": ингредиент " + ing + " чужого героя");
            }
        }
        for (HeroDef h : content.heroes().values()) {
            RunState run = new RunState("t", h, content, new Random(2));
            for (RecipeDef r : run.recipes()) {
                assertTrue(content.item(r.result()).availableFor(h.id()), h.id() + " собирает чужое: " + r.id());
            }
        }
    }
}
