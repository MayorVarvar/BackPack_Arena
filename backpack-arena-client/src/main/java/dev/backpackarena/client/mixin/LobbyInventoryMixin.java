package dev.backpackarena.client.mixin;

import dev.backpackarena.client.InventoryAccess;
import dev.backpackarena.client.net.LobbyPackets;
import dev.backpackarena.lobby.LobbyAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class LobbyInventoryMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void backpackarena$openMatchBag(Screen next, CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        if (client.screen != null || !(next instanceof InventoryScreen || next instanceof CreativeModeInventoryScreen)) return;
        if (!InventoryAccess.enabled(client) || !InventoryAccess.inMatch(client)) return;
        LobbyPackets.send(0, LobbyAction.OPEN);
        ci.cancel();
    }
}
