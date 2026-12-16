package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Предмет «Backpack Arena» в хотбаре вне матча: ПКМ открывает главное меню, поэтому
 * играть можно без команд. Предмет нельзя выбросить или переложить. В матче хотбар
 * занят кнопками управления ({@link Controls}), после матча предмет выдаётся снова.
 */
public final class LobbyItem implements Listener {

    private static final int SLOT = 8;

    private final BackpackArenaPlugin plugin;
    private final NamespacedKey key;

    public LobbyItem(BackpackArenaPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "lobby_menu");
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("lobby-item", true);
    }

    public ItemStack create() {
        ItemStack stack = ItemRenderer.button("menu_logo", Material.CHEST, "Backpack Arena", Palette.GOLD,
                "ПКМ — главное меню: играть, герои, профиль, улучшения");
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }

    public boolean isLobbyItem(ItemStack stack) {
        return stack != null && stack.hasItemMeta()
                && stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** Кладёт предмет в последний слот хотбара (или в первый свободный), если его ещё нет. */
    public void give(Player player) {
        if (!enabled() || plugin.sessions().inMatch(player)) return;
        PlayerInventory inv = player.getInventory();
        for (ItemStack s : inv.getContents()) {
            if (isLobbyItem(s)) return;
        }
        ItemStack item = Icons.packLoaded(player) ? create() : stripIcon(create());
        if (inv.getItem(SLOT) == null) {
            inv.setItem(SLOT, item);
        } else {
            int free = inv.firstEmpty();
            if (free >= 0) {
                inv.setItem(free, item);
            }
        }
    }

    private static ItemStack stripIcon(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(null);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Перевыдаёт предмет с иконкой, когда игрок загрузил пак. */
    public void refresh(Player player) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isLobbyItem(inv.getItem(i))) {
                inv.setItem(i, Icons.packLoaded(player) ? create() : stripIcon(create()));
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        give(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> give(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPack(PlayerResourcePackStatusEvent event) {
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            plugin.getServer().getScheduler().runTask(plugin, () -> refresh(event.getPlayer()));
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (!isLobbyItem(event.getItem()) || plugin.sessions().inMatch(event.getPlayer())) return;
        event.setCancelled(true);
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK
                || event.getAction() == Action.LEFT_CLICK_AIR) {
            new MainMenu(plugin, event.getPlayer()).open();
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (isLobbyItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (isLobbyItem(event.getMainHandItem()) || isLobbyItem(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || plugin.sessions().inMatch(player)) return;
        boolean hotbarSwap = event.getHotbarButton() >= 0
                && isLobbyItem(player.getInventory().getItem(event.getHotbarButton()));
        if (isLobbyItem(event.getCurrentItem()) || isLobbyItem(event.getCursor()) || hotbarSwap) {
            event.setCancelled(true);
            if (List.of(ClickType.LEFT, ClickType.RIGHT).contains(event.getClick()) && isLobbyItem(event.getCurrentItem())
                    && !(event.getView().getTopInventory().getHolder(false) instanceof Menu)) {
                plugin.getServer().getScheduler().runTask(plugin, () -> new MainMenu(plugin, player).open());
            }
        }
    }
}
