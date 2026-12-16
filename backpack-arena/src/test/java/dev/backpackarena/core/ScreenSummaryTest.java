package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.combat.FighterSpec;
import dev.backpackarena.core.combat.engine.BuildSummary;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.RecipeProgress;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.run.RunState;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Числа экрана рюкзака: сводка сборки и рецепты, близкие к крафту. */
class ScreenSummaryTest {

    private static final double EPS = 1e-9;

    private final GameContent content = TestContent.get();

    private RunState emptyRun(String hero) {
        RunState run = new RunState("t", content.hero(hero), content, new Random(1));
        for (PlacedPiece p : List.copyOf(run.grid().items())) {
            run.grid().remove(p);
        }
        run.storage().clear();
        run.grid().place(run.newInstance(content.item("great_backpack")), 4, 0);
        return run;
    }

    @Test
    void emptyBackpackShowsHeroBase() {
        RunState run = emptyRun("bastion");
        BuildSummary s = BuildSummary.of(FighterSpec.of(run));

        assertEquals(0, s.damage(), EPS);
        assertEquals(0, s.block(), EPS);
        assertEquals(0, s.heal(), EPS);
        assertEquals(run.hero().startArmor() + run.heroBonus("start-armor") + run.relicMod("start-armor"),
                s.defense(), EPS);
        assertEquals(run.hero().maxStamina() + run.heroBonus("max-stamina") + run.relicMod("max-stamina"),
                s.stamina(), EPS);
        assertEquals(run.hero().critChance() + run.heroBonus("crit") + run.relicMod("crit"), s.crit(), EPS);
    }

    @Test
    void itemsAddDamageArmorBlockAndHeal() {
        RunState run = emptyRun("bastion");
        BuildSummary base = BuildSummary.of(FighterSpec.of(run));
        // щит: +15 брони в начале боя и блок 3 с шансом 30%; яблоко: 3 здоровья каждые 4 с;
        // деревянный меч: 3–5 урона, меткость 85%, перезарядка 1,8 с
        run.grid().place(run.newInstance(content.item("shield")), 4, 0);
        run.grid().place(run.newInstance(content.item("apple")), 6, 0);
        run.grid().place(run.newInstance(content.item("wooden_sword")), 6, 1);

        BuildSummary s = BuildSummary.of(FighterSpec.of(run));
        assertEquals(base.defense() + 15, s.defense(), EPS);
        assertEquals(3 * 0.3, s.block(), EPS);
        assertEquals(3.0 / 4, s.heal(), EPS);
        double accuracy = Math.min(1, 0.85 + run.heroBonus("accuracy"));
        double critFactor = 1 + Math.min(1, base.crit())
                * (run.hero().critMultiplier() + run.heroBonus("crit-damage") - 1);
        assertEquals(4 * critFactor * accuracy / 1.8, s.damage(), EPS);
        assertEquals(base.stamina(), s.stamina(), EPS);
    }

    @Test
    void recipesClosestToCraftComeFirst() {
        RunState run = emptyRun("bastion");
        assertTrue(RecipeProgress.closest(run, List.of(), 3).isEmpty());

        // щит в хранилище — половина «Шипастого щита» (щит + кактус)
        run.storage().add(run.newInstance(content.item("shield")));
        RecipeProgress half = RecipeProgress.closest(run, List.of(), 3).get(0);
        assertEquals("spiked_shield", half.recipe().id());
        assertEquals(1, half.owned());
        assertEquals(2, half.total());

        // кактус на курсоре тоже у игрока: рецепт собран и стоит первым
        RecipeProgress full = RecipeProgress.closest(run, List.of(run.newInstance(content.item("cactus"))), 3).get(0);
        assertEquals("spiked_shield", full.recipe().id());
        assertEquals(1.0, full.fraction(), EPS);
        assertEquals(0, full.missing());
    }

    @Test
    void repeatedIngredientsCountByNumber() {
        // «Улей» Бортника: пчела, пчела, мёд — одна пчела даёт 1 из 3, а не 2
        RunState run = emptyRun("bortnik");
        run.storage().add(run.newInstance(content.item("bee")));
        RecipeProgress hive = RecipeProgress.closest(run, List.of(), 10).stream()
                .filter(p -> p.recipe().id().equals("beehive")).findFirst().orElseThrow();
        assertEquals(1, hive.owned());
        assertEquals(3, hive.total());

        run.storage().add(run.newInstance(content.item("bee")));
        hive = RecipeProgress.closest(run, List.of(), 10).stream()
                .filter(p -> p.recipe().id().equals("beehive")).findFirst().orElseThrow();
        assertEquals(2, hive.owned());
    }

    @Test
    void limitCutsTheList() {
        RunState run = emptyRun("bastion");
        run.storage().add(run.newInstance(content.item("shield")));
        run.storage().add(run.newInstance(content.item("apple")));
        run.storage().add(run.newInstance(content.item("cactus")));
        assertTrue(RecipeProgress.closest(run, List.of(), 10).size() >= 2);
        assertEquals(1, RecipeProgress.closest(run, List.of(), 1).size());
        assertTrue(RecipeProgress.closest(run, List.of(), 0).isEmpty());
    }
}
