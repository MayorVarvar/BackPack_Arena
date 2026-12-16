package dev.backpackarena.client;

import dev.backpackarena.client.net.LobbyPackets;
import dev.backpackarena.lobby.LobbyAction;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;

/** Вне арены ванильные окна и интерфейс игрока остаются без изменений. */
public final class InventoryAccess {
    private InventoryAccess() {}

    public static boolean enabled(Minecraft client) {
        return InventoryPreference.enabled() && client.player != null && client.getConnection() != null
                && ClientPlayNetworking.canSend(LobbyPackets.Action.TYPE);
    }

    /** В матче слот 4 содержит кнопку Controls.BACKPACK. Решение об открытии рюкзака принимает Paper. */
    public static boolean inMatch(Minecraft client) {
        if (CombatOverlay.active()) return true;
        CustomData tag = client.player.getInventory().getItem(4).get(DataComponents.CUSTOM_DATA);
        return tag != null && tag.contains("PublicBukkitValues")
                && "BACKPACK".equals(tag.copyTag().getCompound("PublicBukkitValues").getString("backpackarena:control"));
    }

    public static Screen replace(Screen next) {
        if (next == null || next.getClass() != InventoryScreen.class) return next;
        Minecraft client = Minecraft.getInstance();
        if (client.screen != null || !canOpen(client) || inMatch(client)) return next;
        return new ArenaInventoryScreen(client.player);
    }

    static boolean canOpen(Minecraft client) {
        return enabled(client) && client.gameMode != null && !client.gameMode.hasInfiniteItems()
                && !client.player.isSpectator() && client.player.containerMenu == client.player.inventoryMenu
                && client.player.inventoryMenu.slots.size() == InventoryLayout.SLOT_COUNT
                && client.getWindow().getWidth() >= InventoryLayout.WIDTH
                && client.getWindow().getHeight() >= InventoryLayout.HEIGHT;
    }

    static void fromCamp(Minecraft client, int revision) {
        LobbyPackets.send(revision, LobbyAction.CLOSE);
        client.setScreen(canOpen(client) && !inMatch(client)
                ? new ArenaInventoryScreen(client.player) : new InventoryScreen(client.player));
    }
}
