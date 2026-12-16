package dev.backpackarena.client;

import dev.backpackarena.ui.MenuIdentity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Только сервер определяет, какие слоты представляют одно и то же действие. */
final class CatalogueEntries {
    record Entry(int slot, String title, List<String> lore, ItemStack icon, int amount, boolean active) {}

    private final ChestMenu menu;
    private final ItemStack[] previous;
    private final int[] counts;
    private int revision = -1;
    private final Map<Integer, Entry> bySlot = new LinkedHashMap<>();

    CatalogueEntries(ChestMenu menu) {
        this.menu = menu;
        previous = new ItemStack[menu.getRowCount() * 9];
        counts = new int[previous.length];
    }

    boolean refresh() {
        boolean changed = revision != menu.getStateId();
        revision = menu.getStateId();
        for (int i = 0; i < previous.length; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (previous[i] != stack || stack.getCount() != counts[i]) changed = true;
            previous[i] = stack;
            counts[i] = stack.getCount();
        }
        if (!changed) return false;
        bySlot.clear();
        for (int i = 0; i < previous.length; i++) {
            ItemStack stack = previous[i];
            if (stack.isEmpty() || stack.has(DataComponents.HIDE_TOOLTIP)) continue;
            int anchor = anchor(i, stack);
            if (anchor != i && bySlot.containsKey(anchor)) continue;
            Component name = stack.getHoverName();
            String title = name.getString().strip();
            if (title.isEmpty()) continue;
            var rawLore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
            List<String> lore = new ArrayList<>();
            for (Component line : rawLore) {
                String plain = line.getString().strip();
                if (!plain.isEmpty()) lore.add(plain);
            }
            bySlot.put(anchor, new Entry(anchor, title, List.copyOf(lore), icon(stack), stack.getCount(), stack.hasFoil()));
        }
        return true;
    }

    private int anchor(int slot, ItemStack stack) {
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name == null) return slot;
        String marker = name.getStyle().getInsertion();
        if (marker == null || !marker.startsWith(MenuIdentity.CELL)) return slot;
        try {
            int anchor = Integer.parseInt(marker.substring(MenuIdentity.CELL.length()));
            return anchor >= 0 && anchor < previous.length ? anchor : slot;
        } catch (NumberFormatException malformed) {
            return slot;
        }
    }

    private static ItemStack icon(ItemStack stack) {
        ItemStack icon = stack.copyWithCount(1);
        ResourceLocation model = icon.get(DataComponents.ITEM_MODEL);
        if (model == null || !model.getNamespace().equals("backpackarena")) return icon;
        String path = model.getPath();
        if (path.equals("blank") || path.startsWith("bar_")) {
            icon.set(DataComponents.ITEM_MODEL, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(icon.getItem()));
        } else if (path.endsWith("_w2") || path.endsWith("_big") || path.endsWith("_l")) {
            icon.set(DataComponents.ITEM_MODEL, model.withPath(path.replaceFirst("(_w2|_big|_l)+$", "")));
        }
        return icon;
    }

    Entry at(int slot) { return bySlot.get(slot); }
    List<Entry> entries() { return List.copyOf(bySlot.values()); }
    Set<Integer> slots() { return bySlot.keySet(); }
}
