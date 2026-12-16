package dev.backpackarena.plugin.gui;

import dev.backpackarena.ui.MenuIdentity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Плитки и полоски меню на несколько слотов: с ресурс-паком слоты прозрачные, их рисует фон экрана. */
public final class Tiles {

    private Tiles() {
    }

    /**
     * Плитка на несколько слотов: во всех слотах одна подсказка; с паком они прозрачные
     * (их рисует фон), а иконку кладёт вызывающий в свой слот.
     */
    public static void tile(Inventory inv, boolean themed, ItemStack item, int... slots) {
        if (slots.length != 0) fill(inv, themed, item, slots[0], slots);
    }

    /** Клиент показывает одну карточку и посылает обычный клик по её исходному слоту. */
    static ItemStack grouped(ItemStack item, int anchor) {
        ItemStack copy = item.clone();
        ItemMeta meta = copy.getItemMeta();
        Component name = meta.displayName();
        if (name != null) {
            meta.displayName(name.insertion(MenuIdentity.CELL + anchor));
            copy.setItemMeta(meta);
        }
        return copy;
    }

    private static void fill(Inventory inv, boolean themed, ItemStack item, int anchor, int[] slots) {
        ItemStack copy = grouped(item, anchor);
        copy.setAmount(1);
        if (themed) {
            ItemMeta meta = copy.getItemMeta();
            meta.setItemModel(new NamespacedKey("backpackarena", "blank"));
            meta.setEnchantmentGlintOverride(false);
            copy.setItemMeta(meta);
        }
        for (int slot : slots) inv.setItem(slot, copy);
    }

    /** Плитка с иконкой: {@code icon} в слот {@code iconSlot}, остальные слоты — прозрачные. */
    public static void tile(Inventory inv, boolean themed, ItemStack icon, int iconSlot, int[] slots) {
        fill(inv, themed, icon, iconSlot, slots);
        inv.setItem(iconSlot, grouped(icon, iconSlot));
    }

    /**
     * Полоска на несколько слотов подряд: в каждом слоте предмет bar_&lt;color&gt;_&lt;0..8&gt; (заполнено
     * восьмых), подсказка у всех одна. Желоб под полоской рисует фон (trough() в tools/gui_bg.py).
     */
    public static void bar(Inventory inv, boolean themed, ItemStack item, double fraction, String color, int... slots) {
        if (slots.length != 0) bar(inv, themed, item, fraction, color, slots[0], slots);
    }

    static void bar(Inventory inv, boolean themed, ItemStack item, double fraction, String color, int anchor, int[] slots) {
        int eighths = (int) Math.round(Math.max(0, Math.min(1, fraction)) * 8 * slots.length);
        for (int i = 0; i < slots.length; i++) {
            ItemStack copy = grouped(item, anchor);
            copy.setAmount(1);
            ItemMeta meta = copy.getItemMeta();
            meta.setEnchantmentGlintOverride(false);    // у пузырька опыта свой блеск — лёг бы на полоску
            copy.setItemMeta(meta);
            if (themed) {
                copy = Icons.icon(copy, "bar_" + color + "_" + Math.max(0, Math.min(8, eighths - 8 * i)));
            }
            inv.setItem(slots[i], copy);
        }
    }

    /** Полоска, растущая справа налево (bar_&lt;color&gt;_r_*): левая сторона сравнения в «Итогах раунда». */
    public static void barReversed(Inventory inv, boolean themed, ItemStack item, double fraction, String color,
                                   int... slots) {
        int[] reversed = new int[slots.length];
        for (int i = 0; i < slots.length; i++) {
            reversed[i] = slots[slots.length - 1 - i];
        }
        bar(inv, themed, item, fraction, color + "_r", reversed);
    }

    /**
     * Плитка в одну строку с иконкой по центру: при чётной ширине иконка {@code _w2} встаёт между
     * двумя средними слотами. {@code icon} null — только ванильный предмет.
     */
    public static void cell(Inventory inv, boolean themed, String icon, Material fallback, String name, TextColor color,
                            int[] slots, String... lore) {
        ItemStack item = ItemRenderer.button(fallback, name, color, lore);
        cell(inv, themed, icon, item, slots);
    }

    public static void cell(Inventory inv, boolean themed, String icon, ItemStack item, int[] slots) {
        int mid = slots.length / 2;
        boolean even = slots.length % 2 == 0;
        ItemStack shown = icon == null ? item : Icons.icon(item, even ? icon + "_w2" : icon);
        tile(inv, themed, shown, even ? slots[mid - 1] : slots[mid], slots);
    }

    /** Слоты прямоугольника: колонки c0..c1, строки r0..r1 включительно. */
    public static int[] rect(int c0, int r0, int c1, int r1) {
        int[] out = new int[(c1 - c0 + 1) * (r1 - r0 + 1)];
        int i = 0;
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                out[i++] = r * 9 + c;
            }
        }
        return out;
    }
}
