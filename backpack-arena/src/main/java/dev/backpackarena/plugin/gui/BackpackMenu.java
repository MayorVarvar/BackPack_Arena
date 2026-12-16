package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.combat.StarResolver;
import dev.backpackarena.core.crafting.CraftingEngine;
import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.grid.PlacedPiece;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.core.model.ItemDef;
import dev.backpackarena.core.run.Fishing;
import dev.backpackarena.core.run.RunState;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.client.ZoneSet;
import dev.backpackarena.plugin.session.PlayerSession;
import dev.backpackarena.plugin.tutorial.TutorialService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/**
 * Рюкзак 6×9 = двойной сундук: слот = клетка (x = slot % 9, y = slot / 9).
 *
 * ЛКМ с пустым курсором — взять предмет (или пустую сумку) на курсор ({@link HandCursor});
 * ЛКМ с предметом на курсоре — положить (клетка = левый верхний угол формы);
 * ПКМ — повернуть на 90° по часовой, Shift+ПКМ — против (все четыре положения);
 * Shift+ЛКМ — заблокировать от крафта.
 *
 * Пока предмет на курсоре: клетки, куда он встанет, блестят; после неудачной попытки на поле
 * виден след формы — зелёные клетки свободны, красные мешают.
 */
public final class BackpackMenu extends Menu {

    private final BackpackArenaPlugin plugin;
    private final PlayerSession session;
    /** След формы после неудачной попытки положить: угол формы и предмет; null — нет. */
    private Cell previewAt;
    private ItemInstance previewItem;
    private int previewRotation;

    public BackpackMenu(BackpackArenaPlugin plugin, Player viewer, PlayerSession session) {
        super(viewer, BackpackGrid.HEIGHT, Component.text("Рюкзак 6×9 · занято "
                + Controls.usedCells(session.run().grid()) + " из " + Controls.bagCells(session.run().grid()), Palette.GOLD),
                GuiTheme.BACKPACK, BackpackScreen.title(plugin, viewer, session, false).orElse(null));
        this.plugin = plugin;
        this.session = session;
    }

    @Override
    protected void draw() {
        RunState run = session.run();
        BackpackGrid grid = run.grid();
        // итоговые предметы с бонусами звёздных клеток (★) — так они и пойдут в бой
        List<PlacedPiece> pieces = grid.items();
        List<ItemDef> resolved = StarResolver.resolve(grid, run::effective, run.relicMod("star-power"));
        Map<PlacedPiece, ItemDef> fighting = new HashMap<>();
        Map<Cell, List<String>> starOwners = new HashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            PlacedPiece p = pieces.get(i);
            fighting.put(p, resolved.get(i));
            for (Cell c : p.item().shape().starsAt(p.x(), p.y())) {
                starOwners.computeIfAbsent(c, k -> new ArrayList<>()).add(p.item().def().name());
            }
        }
        for (int y = 0; y < BackpackGrid.HEIGHT; y++) {
            for (int x = 0; x < BackpackGrid.WIDTH; x++) {
                Cell cell = new Cell(x, y);
                int slot = y * BackpackGrid.WIDTH + x;
                PlacedPiece item = grid.itemAt(cell);
                PlacedPiece bag = grid.bagAt(cell);
                List<String> from = starOwners.get(cell);
                CellLook look = bag == null ? CellLook.NONE : CellLook.of(grid, bag, cell, from != null);
                if (item != null) {
                    ItemInstance inst = item.item();
                    List<String> extra = new ArrayList<>();
                    if (Fishing.isRod(inst.def())) {
                        extra.add("Шанс улова " + run.fishing().chance(grid, item) + "% · работает лучшая удочка");
                    }
                    int stars = inst.shape().stars().size();
                    if (stars > 0) {
                        extra.add("★ на звёздах: " + grid.starNeighbours(item).size() + " из " + stars);
                    }
                    if (from != null) {
                        extra.add("★ стоит на звезде: " + String.join(", ", from));
                    }
                    extra.add("ЛКМ — взять · ПКМ — повернуть на 90° · Shift+ПКМ — обратно");
                    extra.add("Shift+ЛКМ — запрет крафта (✕)");
                    // в паке все клетки предмета — кожа сумки, а картинку во всю форму рисует правая нижняя
                    var shown = look.withPiece(item, cell).apply(RecipeHints.apply(
                            ItemRenderer.item(fighting.get(item), inst, -1, false, extra),
                            run.content(), inst.craftLocked() ? null : CraftingEngine.hint(run, inst.def(), item)));
                    var meta = shown.getItemMeta();
                    meta.displayName(meta.displayName().insertion("ba.piece/" + inst.id()));
                    shown.setItemMeta(meta);
                    getInventory().setItem(slot, shown);
                } else if (bag != null && from != null) {
                    getInventory().setItem(slot, PlacementHints.handHint(GridCells.starCell(bag.item().def(), look, from),
                            grid, cell, session.hand()));
                } else if (bag != null) {
                    getInventory().setItem(slot, PlacementHints.handHint(GridCells.bagCell(bag.item().def(), look),
                            grid, cell, session.hand()));
                } else {
                    getInventory().setItem(slot, PlacementHints.handHint(GridCells.emptyCell(), grid, cell, session.hand()));
                }
            }
        }
        drawPreview(grid);
        Controls.render(viewer, session);
    }

    /** След формы после неудачной попытки: зелёные клетки свободны, красные мешают, жёлтые — звёзды. */
    private void drawPreview(BackpackGrid grid) {
        ItemInstance hand = session.hand();
        if (previewAt == null || hand == null || hand != previewItem || hand.rotation() != previewRotation) {
            previewAt = null;
            return;
        }
        String name = hand.def().name();
        for (Cell c : hand.shape().starsAt(previewAt.x(), previewAt.y())) {
            if (BackpackGrid.inBounds(c) && grid.itemAt(c) == null) {
                mark(c, CellLook.Hint.STAR, Material.YELLOW_STAINED_GLASS_PANE, "★ Звезда «" + name + "»",
                        Palette.GOLD, "Предмет рядом на этой клетке даст бонус");
            }
        }
        for (Cell c : hand.shape().at(previewAt.x(), previewAt.y())) {
            if (!BackpackGrid.inBounds(c)) continue;
            PlacedPiece other = grid.itemAt(c);
            boolean free = other == null && grid.bagAt(c) != null;
            String why = free ? "✔ клетка свободна" : other != null ? "✖ занято: " + other.item().def().name()
                    : "✖ здесь нет сумки";
            mark(c, free ? CellLook.Hint.OK : CellLook.Hint.BAD, free ? Material.LIME_STAINED_GLASS_PANE
                    : Material.RED_STAINED_GLASS_PANE, "Предпросмотр: «" + name + "»", free ? Palette.LIME : Palette.RED, why);
        }
    }

    private void mark(Cell c, CellLook.Hint hint, Material pane, String title, TextColor color, String line) {
        int slot = c.y() * BackpackGrid.WIDTH + c.x();
        getInventory().setItem(slot, PlacementHints.preview(viewer, getInventory().getItem(slot), hint, pane, title,
                color, line));
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        interactCell(slot, event.isRightClick(), event.isShiftClick());
    }

    /** Перенос одним жестом: окно могло обновиться, пока игрок держал кнопку мыши. */
    void dragPiece(int from, int to, int expectedId) {
        if (session.inBattle() || session.hand() != null || to < 0 || to >= 54 || from < 0 || from == to) return;
        BackpackGrid grid = session.run().grid();
        if (from < 54) {
            PlacedPiece piece = grid.itemAt(new Cell(from % 9, from / 9));
            if (piece == null || piece.item().id() != expectedId) return;
            grid.remove(piece);
            session.setHand(piece.item());
        } else {
            int index = from - 54;
            var storage = session.run().storage();
            if (StorageLid.hidden(viewer, session) || index >= Controls.STORAGE_SLOTS || index >= storage.size()
                    || storage.get(index).id() != expectedId) return;
            session.setHand(storage.remove(index));
        }
        interactCell(to, false, false);
    }

    private void interactCell(int slot, boolean right, boolean shift) {
        BackpackGrid grid = session.run().grid();
        Cell cell = new Cell(slot % BackpackGrid.WIDTH, slot / BackpackGrid.WIDTH);
        PlacedPiece item = grid.itemAt(cell);
        ItemInstance hand = session.hand();
        previewAt = null;

        if (right) {
            boolean back = shift;
            if (hand != null) {
                rotateHand(hand, back);
            } else if (item != null) {
                rotateInPlace(grid, item, back);
            }
        } else if (shift && item != null) {
            item.item().setCraftLocked(!item.item().craftLocked());
            Msg.bar(viewer, item.item().craftLocked() ? "✕ Запрет крафта: предмет не будет использован"
                    : "Запрет крафта снят", Palette.GOLD);
        } else if (hand != null) {
            if (!hand.def().isBag() && grid.bagAt(cell) == null && item == null) {
                if (session.dropIntoTray(slot, viewer.getWorld().getGameTime())) {
                    viewer.playSound(viewer.getLocation(), Sound.ITEM_BUNDLE_INSERT, 0.7f, 0.8f);
                    Msg.bar(viewer, "«" + hand.def().name() + "» падает в хранилище", Palette.GOLD);
                } else {
                    Msg.bar(viewer, "Хранилище заполнено", Palette.RED);
                }
                render();
                return;
            }
            BackpackGrid.Result r = grid.place(hand, cell.x(), cell.y());
            if (r != BackpackGrid.Result.OK) {
                // след формы на поле: видно, какие клетки мешают
                previewAt = cell;
                previewItem = hand;
                previewRotation = hand.rotation();
            }
            if (r == BackpackGrid.Result.OK) {
                session.setHand(null);
                viewer.playSound(viewer.getLocation(), Sound.ITEM_BUNDLE_INSERT, 0.8f, 1f);
                if (!hand.def().isBag()) {
                    plugin.tutorial().on(viewer, TutorialService.Trigger.PLACED);
                }
            } else {
                Msg.bar(viewer, r.message(), NamedTextColor.RED);
                viewer.playSound(viewer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
            }
        } else if (item != null) {
            grid.remove(item);
            take(item.item());
        } else {
            PlacedPiece bag = grid.bagAt(cell);
            if (bag != null) {
                BackpackGrid.Result r = grid.remove(bag);
                if (r == BackpackGrid.Result.OK) {
                    take(bag.item());
                } else {
                    Msg.bar(viewer, r.message(), NamedTextColor.RED);
                }
            }
        }
        render();
    }

    private void take(ItemInstance taken) {
        session.setHand(taken);
        viewer.playSound(viewer.getLocation(), Sound.ITEM_BUNDLE_REMOVE_ONE, 0.8f, 1f);
        Msg.bar(viewer, "«" + taken.def().name() + "» на курсоре · ЛКМ — положить, ПКМ — повернуть", Palette.GOLD);
    }

    private void rotateHand(ItemInstance hand, boolean back) {
        if (!(back ? hand.rotateBack() : hand.rotate())) {
            Msg.bar(viewer, "Этот предмет нельзя поворачивать", NamedTextColor.RED);
            return;
        }
        Msg.bar(viewer, "«" + hand.def().name() + "»: " + hand.rotation() * 90 + "°", Palette.GOLD);
        viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, back ? 1.1f : 1.4f);
        plugin.tutorial().on(viewer, TutorialService.Trigger.ROTATED);
    }

    /**
     * Поворот на месте: следующее положение, в которое предмет помещается (по кругу, до 270°).
     * Если не помещается ни в одно — остаётся как был.
     */
    private void rotateInPlace(BackpackGrid grid, PlacedPiece piece, boolean back) {
        ItemInstance inst = piece.item();
        if (!inst.def().rotatable()) {
            Msg.bar(viewer, "Этот предмет нельзя поворачивать", NamedTextColor.RED);
            return;
        }
        grid.remove(piece);
        int original = inst.rotation();
        for (int turn = 1; turn < 4; turn++) {
            inst.setRotation(original + (back ? -turn : turn));
            if (grid.place(inst, piece.x(), piece.y()) == BackpackGrid.Result.OK) {
                Msg.bar(viewer, "«" + inst.def().name() + "»: " + inst.rotation() * 90 + "°"
                        + (turn > 1 ? " (промежуточные положения не помещались)" : ""), Palette.GOLD);
                viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, back ? 1.1f : 1.4f);
                plugin.tutorial().on(viewer, TutorialService.Trigger.ROTATED);
                return;
            }
        }
        inst.setRotation(original);
        grid.place(inst, piece.x(), piece.y());
        Msg.bar(viewer, "Не хватает места для поворота", NamedTextColor.RED);
    }

    @Override
    public void clickBottom(int slot, InventoryClickEvent event) {
        plugin.matches().controls().clickInventory(viewer, session, slot, event);
        render();
    }

    @Override
    protected void opened() {
        HandCursor.show(viewer, session);
    }

    /**
     * Экран во весь экран по картинке-примеру: характеристики, реликвии, рецепты, уровень, соперник и
     * подсказки по ситуации (след неудачной попытки на поле — подсказка, что мешает).
     */
    @Override
    protected Optional<Component> screenTitle() {
        return BackpackScreen.title(plugin, viewer, session, previewAt != null);
    }

    /** Игроку с модом — кнопки полосы сверху, ряд хотбара в окне спрятан. */
    @Override
    protected Optional<ZoneSet> zones() {
        return BackpackScreen.zones(viewer, session, rows());
    }

    @Override
    protected void clickZone(String zoneId, boolean right, boolean shift) {
        TopBar.click(plugin, viewer, session, zoneId, right, Controls.Control.BACKPACK);
    }

    @Override
    boolean showsHand() {
        return true;
    }
}
