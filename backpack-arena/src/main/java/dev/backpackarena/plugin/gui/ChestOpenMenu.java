package dev.backpackarena.plugin.gui;

import dev.backpackarena.core.meta.Reward;
import dev.backpackarena.plugin.BackpackArenaPlugin;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Открытие сундука или лутбокса: сверху сам сундук, ниже по очереди появляются монеты,
 * карточки и самоцветы — каждый со звуком. Награда уже зачислена, экран её только показывает.
 */
public final class ChestOpenMenu extends Menu {

    private static final int CHEST = 13;
    private static final int[] REWARD_SLOTS = {20, 22, 24};
    private static final int[] BACK = {45, 46};

    private final BackpackArenaPlugin plugin;
    private final String icon;
    private final String name;
    private final Reward reward;
    private final Runnable back;
    private int shown;

    public ChestOpenMenu(BackpackArenaPlugin plugin, Player viewer, String icon, String name, Reward reward, Runnable back) {
        super(viewer, 6, Component.text(name, Palette.GOLD), GuiTheme.CHEST_REWARD);
        this.plugin = plugin;
        this.icon = icon;
        this.name = name;
        this.reward = reward;
        this.back = back;
    }

    @Override
    public void open() {
        super.open();
        viewer.playSound(viewer.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1f);
        for (int i = 1; i <= parts().size(); i++) {
            int n = i;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (viewer.getOpenInventory().getTopInventory().getHolder(false) == this) {
                    shown = n;
                    render();
                    viewer.playSound(viewer.getLocation(), n == parts().size() ? Sound.ENTITY_PLAYER_LEVELUP
                            : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 0.9f + 0.15f * n);
                }
            }, 8L * i);
        }
    }

    private List<ItemStack> parts() {
        List<ItemStack> list = new ArrayList<>();
        if (reward.coins() > 0) {
            list.add(ItemRenderer.button("tile_shop", Material.GOLD_NUGGET, "+" + reward.coins() + " монет", Palette.GOLD,
                    "Тратятся в «Магазине»"));
        }
        if (reward.cards() > 0) {
            list.add(ItemRenderer.button("tile_cards", Material.PAPER, "+" + reward.cards() + " карт", Palette.BLUE,
                    "Редкость каждой карты — случайная (подробно — в чате)",
                    "Карта улучшает предметы своей редкости: «Коллекции → Карты»"));
        }
        if (reward.gems() > 0) {
            list.add(ItemRenderer.button("tile_gems", Material.EMERALD, "+" + reward.gems() + " самоцветов", Palette.GREEN,
                    "Открывают новых героев"));
        }
        return list;
    }

    @Override
    protected void draw() {
        Inventory inv = getInventory();
        Palette.fill(inv, Palette.PANEL);
        for (int i = 9; i < 36; i++) {
            inv.setItem(i, Palette.pane(Palette.SLOT));
        }
        inv.setItem(CHEST, ItemRenderer.button(icon, Material.CHEST, name, Palette.GOLD, "Открыт!"));
        List<ItemStack> parts = parts();
        int start = (REWARD_SLOTS.length - parts.size()) / 2;
        for (int i = 0; i < shown && i < parts.size(); i++) {
            inv.setItem(REWARD_SLOTS[start + i], parts.get(i));
        }
        BigTiles.wide(inv, GuiTheme.themed(viewer), ItemRenderer.button(Material.ARROW, "← Назад", Palette.TEXT), BACK);
    }

    @Override
    public void clickTop(int slot, InventoryClickEvent event) {
        if (BigTiles.in(slot, BACK)) {
            back.run();
        }
    }
}
