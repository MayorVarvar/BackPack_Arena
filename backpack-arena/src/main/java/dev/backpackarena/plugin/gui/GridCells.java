package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.ItemDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Клетки рюкзака: клетка сумки, звёздная клетка и пустая клетка. */
public final class GridCells {

    private GridCells() {
    }

    /** Пустая клетка сумки: в паке — кожа сумки ({@link CellLook}), без пака — стеклянная панель её цвета. */
    public static ItemStack bagCell(ItemDef bag, CellLook look) {
        ItemStack stack = new ItemStack(pane(look));
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain(bag.name() + " — свободно", Palette.SOFT));
        meta.lore(List.of(
                Msg.plain("Клетка сумки — сюда кладутся предметы", Palette.MUTED),
                Msg.plain("ЛКМ с предметом — положить (клетка = левый верх)", Palette.MUTED),
                Msg.plain("ЛКМ без предмета — забрать пустую сумку", Palette.MUTED)));
        stack.setItemMeta(meta);
        return look.apply(Icons.icon(stack, CellLook.BAG_SLOT));
    }

    /** Пустая клетка сумки, которая является звёздной (★) для соседних предметов. */
    public static ItemStack starCell(ItemDef bag, CellLook look, List<String> owners) {
        ItemStack stack = bagCell(bag, look);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain("★ Звёздная клетка", Palette.GOLD));
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.plain("Звезда предмета: " + String.join(", ", owners), Palette.SOFT));
        lore.add(Msg.plain("Поставьте сюда подходящий предмет — он получит бонус", Palette.MUTED));
        lore.add(Msg.plain("ЛКМ с предметом — положить", Palette.MUTED));
        meta.lore(lore);
        // в паке звезда нарисована на клетке; без пака — блеск стеклянной панели
        meta.setEnchantmentGlintOverride(!Icons.has(CellLook.BAG_SLOT));
        stack.setItemMeta(meta);
        return stack;
    }

    /** Клетка вне сумок. */
    public static ItemStack emptyCell() {
        ItemStack stack = new ItemStack(Palette.SLOT);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Msg.plain("Пусто", Palette.MUTED));
        meta.lore(List.of(Msg.plain("Пусто — сюда ставятся сумки", Palette.MUTED)));
        stack.setItemMeta(meta);
        return Icons.icon(stack, "blank");     // с паком — прозрачная, видна клетка фона
    }

    /** Стеклянная панель цвета кожи сумки — для игроков без пака. */
    private static Material pane(CellLook look) {
        String color = look.leather().replaceAll("_\\d+$", "");
        Material m = Material.matchMaterial(color.toUpperCase(Locale.ROOT) + "_STAINED_GLASS_PANE");
        return m != null ? m : Material.BROWN_STAINED_GLASS_PANE;
    }
}
