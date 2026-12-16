package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.model.Rarity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Цвета и «панели» из дизайна экранов: тёмный фон, золотой акцент, приглушённые подписи.
 * Фон сундука рисуется стеклянными панелями без названия, как рамки панелей в макете.
 */
public final class Palette {

    public static final TextColor GOLD = TextColor.color(0xF2C14E);
    public static final TextColor TEXT = TextColor.color(0xE8E6E3);
    public static final TextColor SOFT = TextColor.color(0xB9BEC6);
    public static final TextColor MUTED = TextColor.color(0x9AA0A8);
    public static final TextColor GREEN = TextColor.color(0x3DDC84);
    public static final TextColor LIME = TextColor.color(0x8FDC6A);
    public static final TextColor RED = TextColor.color(0xFF8A8A);
    public static final TextColor CYAN = TextColor.color(0x5EE0E6);
    public static final TextColor PURPLE = TextColor.color(0xC07BFF);
    public static final TextColor BLUE = TextColor.color(0x5AA9FF);
    public static final TextColor HP = TextColor.color(0xE0384F);
    public static final TextColor ARMOR = TextColor.color(0x9FB4C8);
    public static final TextColor STAMINA = TextColor.color(0xF0C53A);
    public static final TextColor MANA = TextColor.color(0x7C8CFF);
    public static final TextColor CRIT = TextColor.color(0xFF9A5A);
    public static final TextColor POISON = TextColor.color(0x7CD65A);
    public static final TextColor EMPTY_BAR = TextColor.color(0x3A3F49);
    // надписи на коже и дереве экранов матча: имена, описания и то, что сейчас недоступно
    public static final TextColor LEATHER_TEXT = TextColor.color(0xF7EBD3);
    public static final TextColor LEATHER_SOFT = TextColor.color(0xE3D2B4);
    public static final TextColor LEATHER_DIM = TextColor.color(0x9C8062);

    /** Фон панели (тёмно-серый) и «ячейка» (чёрный), как .pnl и .slot в макете. */
    public static final Material PANEL = Material.GRAY_STAINED_GLASS_PANE;
    public static final Material SLOT = Material.BLACK_STAINED_GLASS_PANE;

    private Palette() {
    }

    public static ItemStack pane(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.empty());
        meta.setHideTooltip(true);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Панель-метка с подписью (бейдж «−33%», «РЕЗЕРВ», заголовок секции). */
    public static ItemStack label(Material material, String text, TextColor color, String... lore) {
        return ItemRenderer.button(material, text, color, lore);
    }

    public static void fill(Inventory inv, Material material) {
        ItemStack bg = pane(material);
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, bg);
        }
    }

    /** Текстовая полоска: ■■■■□□□□□□ — заменяет полосы характеристик из макета. */
    public static Component bar(double value, double max, int length, TextColor color) {
        int filled = max <= 0 ? 0 : (int) Math.round(Math.max(0, Math.min(1, value / max)) * length);
        return Component.text("■".repeat(filled), color)
                .append(Component.text("■".repeat(length - filled), EMPTY_BAR))
                .decoration(TextDecoration.ITALIC, false);
    }

    /** Стекло цвета редкости — для превью формы предмета и полосок. */
    public static Material rarityPane(Rarity rarity) {
        return switch (rarity) {
            case COMMON -> Material.WHITE_STAINED_GLASS_PANE;
            case RARE -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case EPIC -> Material.PURPLE_STAINED_GLASS_PANE;
            case LEGENDARY -> Material.ORANGE_STAINED_GLASS_PANE;
            case MYTHIC -> Material.RED_STAINED_GLASS_PANE;
            case UNIQUE -> Material.YELLOW_STAINED_GLASS_PANE;
        };
    }
}
