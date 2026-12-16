package dev.backpackarena.plugin.gui;

import dev.backpackarena.plugin.BackpackArenaPlugin;
import dev.backpackarena.plugin.session.PlayerSession;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Перехватывает все клики в меню и в инвентаре игрока во время матча.
 * Предметы режима никогда не попадают в обычный инвентарь как «настоящие» вещи.
 */
public final class MenuListener implements Listener {

    private final BackpackArenaPlugin plugin;

    public MenuListener(BackpackArenaPlugin plugin) {
        this.plugin = plugin;
        Controls.init(plugin);
        HandCursor.init(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder holder = event.getView().getTopInventory().getHolder(false);
        boolean inMatch = plugin.sessions().inMatch(player);
        // двойной клик приходит вторым событием после обычного: без этой проверки кнопка срабатывает дважды
        boolean doubleClick = event.getClick() == ClickType.DOUBLE_CLICK;
        if (!(holder instanceof Menu menu)) {
            if (inMatch) {
                // инвентарь игрока без меню (клавиша E): хотбар и хранилище работают как кнопки
                event.setCancelled(true);
                if (!doubleClick && event.getClickedInventory() == player.getInventory()) {
                    PlayerSession session = plugin.sessions().get(player);
                    plugin.matches().controls().clickInventory(player, session, event.getSlot(), event);
                }
            }
            return;
        }
        event.setCancelled(true);
        Inventory clicked = event.getClickedInventory();
        if (doubleClick || menu.hidesSlot(event.getRawSlot())) return;
        if (clicked == null) {
            // клик мимо окна с предметом на курсоре — вернуть его в хранилище (выбросить нельзя)
            if (inMatch && event.getSlotType() == InventoryType.SlotType.OUTSIDE) {
                plugin.matches().controls().putAway(player, plugin.sessions().get(player));
            }
            return;
        }
        if (clicked == event.getView().getTopInventory()) {
            menu.clickTop(event.getSlot(), event);
        } else if (inMatch) {
            menu.clickBottom(event.getSlot(), event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu
                || (event.getWhoClicked() instanceof Player p && plugin.sessions().inMatch(p))) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        // событие приходит до того, как ванилла вернёт предмет с курсора в инвентарь (или бросит его при выходе)
        HandCursor.hide(player);

        // при смене меню рука остаётся у игрока; при выходе с сервера матч закроет onQuit
        InventoryCloseEvent.Reason reason = event.getReason();
        if (reason == InventoryCloseEvent.Reason.OPEN_NEW || reason == InventoryCloseEvent.Reason.DISCONNECT) return;
        if (event.getInventory().getHolder(false) instanceof Menu menu) {
            menu.onClose();
        }
        plugin.matches().controls().closed(player, plugin.sessions().get(player));
    }

    @EventHandler(ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!plugin.sessions().inMatch(player)) return;
        event.setCancelled(true);
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            Controls.Control control = Controls.controlOf(event.getItem());
            if (control != null) {
                plugin.matches().controls().use(player, plugin.sessions().get(player), control);
            }
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.sessions().inMatch(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (plugin.sessions().inMatch(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && plugin.sessions().inMatch(p)) {
            event.setCancelled(true);
        }
    }
}
