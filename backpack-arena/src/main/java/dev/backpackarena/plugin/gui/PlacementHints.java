package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.grid.BackpackGrid;
import dev.backpackarena.core.grid.ItemInstance;
import dev.backpackarena.core.model.Cell;
import dev.backpackarena.plugin.pack.ResourcePackService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Подсказки размещения в рюкзаке: встанет ли предмет из руки на клетку и клетки предпросмотра формы. */
final class PlacementHints {

    private PlacementHints() {
    }

    /**
     * С предметом в руке: на свободной клетке — сюда ли он встанет (блеск — да) и схема формы.
     */
    static ItemStack handHint(ItemStack stack, BackpackGrid grid, Cell cell, ItemInstance hand) {
        if (hand == null) return stack;
        BackpackGrid.Result r = grid.check(hand, cell.x(), cell.y());
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
        lore.add(Component.empty());
        if (r == BackpackGrid.Result.OK) {
            lore.add(Msg.plain("✔ «" + hand.def().name() + "» встанет сюда · ЛКМ — положить", Palette.LIME));
            meta.setEnchantmentGlintOverride(true);
        } else {
            lore.add(Msg.plain("✖ Отсюда не встанет: " + r.message().toLowerCase(Locale.ROOT), Palette.RED));
        }
        for (String line : ShapeDiagram.lore(hand.def().name(), hand.shape())) {
            lore.add(Msg.plain(line, Palette.SOFT));
        }
        lore.add(Msg.plain("ПКМ — повернуть · Shift+ПКМ — обратно", Palette.MUTED));
        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    /**
     * Клетка следа формы. В паке клетка остаётся как была и подсвечивается ({@link CellLook.Hint}):
     * у занятой клетки картинка предмета не пропадает. Без пака — цветная стеклянная панель.
     */
    static ItemStack preview(Player viewer, ItemStack current, CellLook.Hint hint, Material pane, String name,
                             TextColor color, String line) {
        if (current == null || !GuiTheme.themed(viewer) || !Icons.has(CellLook.BAG_SLOT)) {
            return previewPane(pane, name, color, line);
        }
        ItemStack stack = current.clone();
        ItemMeta meta = stack.getItemMeta();
        NamespacedKey model = meta.getItemModel();
        if (model == null || model.getKey().equals("blank")) {
            // клетка вне сумок: пустая модель клетки пака умеет подсветку
            meta.setItemModel(new NamespacedKey(ResourcePackService.NAMESPACE, CellLook.BAG_SLOT));
        }
        CellLook.hint(meta, hint);
        meta.displayName(Msg.plain(name, color));
        meta.lore(lore(line));
        meta.setEnchantmentGlintOverride(false);
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack previewPane(Material material, String name, TextColor color, String line) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(name, color));
        meta.lore(lore(line));
        stack.setItemMeta(meta);
        return stack;
    }

    private static List<Component> lore(String line) {
        return List.of(Msg.plain(line, Palette.SOFT),
                Msg.plain("Сдвиньте или поверните предмет (ПКМ) и попробуйте снова", Palette.MUTED));
    }
}
