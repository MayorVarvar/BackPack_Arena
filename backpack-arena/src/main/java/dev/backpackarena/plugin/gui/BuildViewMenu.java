package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.build.SavedBuild;
import dev.backpackarena.core.content.GameContent;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

/**
 * Расположение сохранённой сборки: та же сетка 6×9, что в рюкзаке, только для просмотра.
 * Любой клик — назад к списку сборок.
 */
public final class BuildViewMenu extends Menu {

    private final Runnable back;
    private final BackpackGrid grid = new BackpackGrid();

    public BuildViewMenu(BackpackArenaPlugin plugin, Player viewer, SavedBuild build, Runnable back) {
        super(viewer, BackpackGrid.HEIGHT, Component.text("Сборка · " + build.name(), Palette.GOLD), GuiTheme.BUILD_DETAIL, Layout.CUSTOM);
        this.back = back;
        GameContent content = plugin.content();
        int id = 1;
        for (List<SavedBuild.Piece> pieces : List.of(build.bags(), build.items())) {
            for (SavedBuild.Piece p : pieces) {
                if (!content.items().containsKey(p.item())) {
                    continue; // предмет удалён из items.yml
                }
                ItemInstance inst = new ItemInstance(id++, content.item(p.item()));
                inst.setRotation(p.rotation());
                grid.place(inst, p.x(), p.y());
            }
        }
    }

    @Override
    protected void draw() {
        drawGrid(getInventory(), grid, "Клик — назад к сборкам");
    }

    /** Сетка рюкзака {@code grid} только для просмотра: сумки, предметы, пустые клетки; {@code lore} — у предметов. */
    static void drawGrid(Inventory inv, BackpackGrid grid, String lore) {
        for (int y = 0; y < BackpackGrid.HEIGHT; y++) {
            for (int x = 0; x < BackpackGrid.WIDTH; x++) {
                Cell cell = new Cell(x, y);
                int slot = y * BackpackGrid.WIDTH + x;
                PlacedPiece item = grid.itemAt(cell);
                PlacedPiece bag = grid.bagAt(cell);
                CellLook look = bag == null ? CellLook.NONE : CellLook.of(grid, bag, cell, false);
                if (item != null) {
                    inv.setItem(slot, look.withPiece(item, cell).apply(ItemRenderer.item(item.item().def(),
                            null, -1, false, List.of(lore))));
                } else if (bag != null) {
                    inv.setItem(slot, GridCells.bagCell(bag.item().def(), look));
                } else {
                    inv.setItem(slot, GridCells.emptyCell());
                }
            }
        }
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        back.run();
    }
}
