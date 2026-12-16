package dev.backpackarena.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.run.RunState;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Индикаторы рецептов (белый / жёлтый / зелёный) и сохранённые сборки. */
class HintsAndBuildsTest {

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
    void hintLevelsFollowBackpack() {
        RunState run = emptyRun("bastion");
        ItemInstance shield = run.newInstance(content.item("shield"));
        run.grid().place(shield, 4, 0);
        PlacedPiece placed = run.grid().find(shield).orElseThrow();

        // только щит — рецепт возможен (белый), не хватает кактуса
        CraftingEngine.Hint hint = CraftingEngine.hint(run, shield.def(), placed);
        assertEquals(CraftingEngine.HintLevel.POSSIBLE, hint.level());
        assertEquals(List.of("cactus"), hint.missing());

        // кактус в хранилище — частично (жёлтый): всё есть, но не рядом
        ItemInstance cactus = run.newInstance(content.item("cactus"));
        run.storage().add(cactus);
        hint = CraftingEngine.hint(run, shield.def(), placed);
        assertEquals(CraftingEngine.HintLevel.PARTIAL, hint.level());
        assertTrue(hint.missing().isEmpty());

        // кактус рядом в рюкзаке — готов (зелёный)
        run.storage().remove(cactus);
        run.grid().place(cactus, 6, 0);
        assertEquals(CraftingEngine.HintLevel.READY, CraftingEngine.hint(run, shield.def(), placed).level());

        // предмет вне рецептов — без индикатора
        assertNull(CraftingEngine.hint(run, content.item("clock"), null));
    }

    @Test
    void buildRoundTripsAndRestoresLayout() {
        RunState run = emptyRun("bastion");
        ItemInstance sword = run.newInstance(content.item("iron_sword"));
        ItemInstance shield = run.newInstance(content.item("shield"));
        run.grid().place(sword, 4, 0);
        run.grid().place(shield, 5, 0);
        SavedBuild build = SavedBuild.of(run, "тест", 42L);
        assertEquals(run.grid().bags().size(), build.bags().size());
        assertEquals(2, build.items().size());

        SavedBuild decoded = new SavedBuild(1, build.name(), build.hero(),
                SavedBuild.decode(SavedBuild.encode(build.bags())),
                SavedBuild.decode(SavedBuild.encode(build.items())), build.relics(), build.updatedAt());
        assertEquals(build.items(), decoded.items());
        assertEquals(build.bags(), decoded.bags());

        // перемешиваем рюкзак и раскладываем обратно по сборке
        for (PlacedPiece p : List.copyOf(run.grid().items())) {
            run.grid().remove(p);
            run.storage().add(p.item());
        }
        assertEquals(build.bags().size() + 2, decoded.applyTo(run));
        assertEquals("iron_sword", run.grid().itemAt(new Cell(4, 0)).item().def().id());
        assertEquals("shield", run.grid().itemAt(new Cell(5, 0)).item().def().id());
        assertTrue(run.storage().isEmpty());
    }
}
