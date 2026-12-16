package dev.backpackarena.plugin.gui;

import java.util.List;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Большие плитки 3×2 слота (как в плиточных меню): фон с узором и подписью рисует пак
 * (tools/gui_bg.py, BIG_LAYOUTS), иконка раздела — предмет в верхнем среднем слоте
 * (tools/ui_icons.py). Остальные 5 слотов плитки прозрачны, но показывают ту же подсказку,
 * поэтому навести и нажать можно в любом месте плитки. Без пака — цветные стёкла.
 */
public final class BigTiles {

    /**
     * @param col колонка плитки 0..2, {@code row} — строка 0..2
     * @param pane цвет стекла для игроков без пака
     */
    public record Tile(int col, int row, String icon, Material fallback, Material pane, String name, TextColor color,
                       List<String> lore) {

        /** Слот иконки: верхний средний слот плитки. */
        public int iconSlot() {
            return row * 18 + col * 3 + 1;
        }

        public boolean contains(int slot) {
            int r = slot / 9;
            int c = slot % 9;
            return r / 2 == row && c / 3 == col && r < 6;
        }
    }

    private BigTiles() {
    }

    public static void draw(Inventory inv, boolean themed, List<Tile> tiles) {
        for (Tile t : tiles) {
            String[] lore = t.lore().toArray(String[]::new);
            ItemStack filler = ItemRenderer.button(t.pane(), t.name(), t.color(), lore);
            filler = Tiles.grouped(filler, t.iconSlot());
            if (themed) {
                ItemMeta meta = filler.getItemMeta();
                meta.setItemModel(new NamespacedKey("backpackarena", "blank"));
                filler.setItemMeta(meta);
            }
            for (int dr = 0; dr < 2; dr++) {
                for (int dc = 0; dc < 3; dc++) {
                    inv.setItem((t.row() * 2 + dr) * 9 + t.col() * 3 + dc, filler);
                }
            }
            if (t.icon() != null) {
                // крупная иконка (_l, 24 px) свисает из верхнего слота во второй ряд плитки
                ItemStack icon = ItemRenderer.button(t.icon() + "_l", t.fallback(), t.name(), t.color(), lore);
                inv.setItem(t.iconSlot(), Tiles.grouped(icon, t.iconSlot()));
            }
        }
    }

    /**
     * Широкая кнопка на несколько слотов нижней панели (подпись нарисована фоном): во всех слотах
     * одна и та же подсказка; с паком слоты прозрачные.
     */
    public static void wide(Inventory inv, boolean themed, ItemStack item, int... slots) {
        if (slots.length == 0) return;
        ItemStack copy = Tiles.grouped(item, slots[0]);
        if (themed) {
            ItemMeta meta = copy.getItemMeta();
            meta.setItemModel(new NamespacedKey("backpackarena", "blank"));
            copy.setItemMeta(meta);
        }
        for (int slot : slots) inv.setItem(slot, copy);
    }

    public static boolean in(int slot, int... slots) {
        for (int s : slots) {
            if (s == slot) return true;
        }
        return false;
    }

    public static Tile at(List<Tile> tiles, int slot) {
        for (Tile t : tiles) {
            if (t.contains(slot)) return t;
        }
        return null;
    }
}
