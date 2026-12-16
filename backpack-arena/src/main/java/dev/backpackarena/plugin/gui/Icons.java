package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.pack.ResourcePackService;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Пиксельные иконки из макета (ресурс-пак). Ключ = имя текстуры в пакe: id предмета,
 * hero_&lt;id&gt;, relic_&lt;id&gt;, ui_gold, ui_heart, ui_trophy, ui_gem, ui_battle, ui_craft,
 * ui_reroll, ui_hand, ui_shop, ui_backpack. Иконка задаётся компонентом item_model,
 * а у игроков без пака снимается в {@link #adapt} — они видят исходный ванильный предмет.
 */
public final class Icons {

    private static ResourcePackService pack;

    private Icons() {
    }

    public static void init(ResourcePackService service) {
        pack = service;
    }

    /** Есть ли иконка в паке сервера. */
    public static boolean has(String key) {
        return pack != null && key != null && pack.hasIcon(key);
    }

    /** Ставит иконку на предмет, если она есть в паке. */
    public static ItemStack icon(ItemStack stack, String key) {
        if (pack == null || key == null || !pack.hasIcon(key)) return stack;
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey(ResourcePackService.NAMESPACE, key));
        stack.setItemMeta(meta);
        return stack;
    }

    public static boolean packLoaded(Player viewer) {
        return pack != null && pack.isLoaded(viewer);
    }

    /** Снимает иконку пака с одного предмета, если игрок пак не загрузил. */
    public static void adapt(Player viewer, ItemStack stack) {
        if (packLoaded(viewer) || stack == null || !stack.hasItemMeta()) return;
        ItemMeta meta = stack.getItemMeta();
        NamespacedKey model = meta.getItemModel();
        if (model != null && ResourcePackService.NAMESPACE.equals(model.getNamespace())) {
            meta.setItemModel(null);
            stack.setItemMeta(meta);
        }
    }

    /** Снимает иконки пака у игрока, который пак не загрузил. */
    public static void adapt(Player viewer, Inventory inventory) {
        if (pack != null && pack.isLoaded(viewer)) return;
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack == null || !stack.hasItemMeta()) continue;
            ItemMeta meta = stack.getItemMeta();
            NamespacedKey model = meta.getItemModel();
            if (model != null && ResourcePackService.NAMESPACE.equals(model.getNamespace())) {
                meta.setItemModel(null);
                stack.setItemMeta(meta);
                inventory.setItem(i, stack);
            }
        }
    }
}
