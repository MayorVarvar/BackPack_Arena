package dev.backpackarena.plugin.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.backpackarena.core.TestContent;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.model.ItemDef;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Вид клеток рюкзака: края сумки, картинка предмета на правой нижней клетке, части в ресурс-паке. */
class CellLookTest {

    private static final Path PACK = Path.of("resourcepack", "assets", "backpackarena");

    private final GameContent content = TestContent.get();

    @Test
    void outerEdgesFollowBagShape() {
        BackpackGrid grid = new BackpackGrid();
        assertEquals(BackpackGrid.Result.OK, grid.place(new ItemInstance(1, content.item("leather_pouch")), 0, 0));
        PlacedPiece bag = grid.bagAt(new Cell(0, 0));

        CellLook topLeft = CellLook.of(grid, bag, new Cell(0, 0), false);
        CellLook bottomRight = CellLook.of(grid, bag, new Cell(1, 1), true);

        assertEquals(List.of(true, false, false, true), topLeft.edges());
        assertEquals(List.of(false, true, true, false), bottomRight.edges());
        assertTrue(bottomRight.star());
        // мешочек BUNDLE — натуральная кожа, узор (x + 2y) mod 4
        assertEquals("leather_3", bottomRight.leather());
    }

    @Test
    void pictureIsDrawnFromBottomRightCellAndTurnsWithItem() {
        BackpackGrid grid = new BackpackGrid();
        assertEquals(BackpackGrid.Result.OK, grid.place(new ItemInstance(1, content.item("great_backpack")), 0, 0));
        ItemInstance sword = new ItemInstance(2, content.item("iron_sword"));
        assertTrue(sword.rotate());
        assertEquals(BackpackGrid.Result.OK, grid.place(sword, 0, 1));
        PlacedPiece piece = grid.itemAt(new Cell(0, 1));
        PlacedPiece bag = grid.bagAt(new Cell(0, 1));

        assertEquals("r1", CellLook.of(grid, bag, new Cell(2, 1), false).withPiece(piece, new Cell(2, 1)).picture());
        assertEquals("none", CellLook.of(grid, bag, new Cell(0, 1), false).withPiece(piece, new Cell(0, 1)).picture());
        assertEquals("c1", CellLook.cursor(sword).picture());
    }

    @Test
    void singleCellItemHasOnePicture() {
        ItemInstance apple = new ItemInstance(1, content.item("apple"));
        apple.setRotation(3);

        assertEquals("c0", CellLook.cursor(apple).picture());
    }

    @Test
    void packHasLeatherForEveryBagAndPicturesForEveryItem() throws IOException {
        List<String> missing = new ArrayList<>();
        for (ItemDef def : content.items().values()) {
            if (def.isBag()) {
                for (int v = 0; v < CellLook.PATTERNS; v++) {
                    String key = "bag/leather_" + CellLook.leather(def.material()) + "_" + v;
                    if (!Files.isRegularFile(PACK.resolve("textures/item/" + key + ".png"))) {
                        missing.add(key);
                    }
                }
                continue;
            }
            int turns = def.shape().width() == 1 && def.shape().height() == 1 ? 1 : 4;
            for (int r = 0; r < turns; r++) {
                String key = "big/" + def.id() + "_r" + r;
                if (!Files.isRegularFile(PACK.resolve("textures/item/" + key + ".png"))
                        || !Files.isRegularFile(PACK.resolve("models/item/" + key + ".json"))
                        || !Files.isRegularFile(PACK.resolve("models/item/big/" + def.id() + "_c" + r + ".json"))) {
                    missing.add(key);
                }
            }
            String definition = Files.readString(PACK.resolve("items/" + def.id() + ".json"));
            if (!definition.contains("\"r0\"") || !definition.contains("\"c0\"")) {
                missing.add("items/" + def.id());
            }
        }
        assertTrue(missing.isEmpty(), "нет в паке: " + missing);
        assertTrue(Files.isRegularFile(PACK.resolve("items/" + CellLook.BAG_SLOT + ".json")));
    }
}
