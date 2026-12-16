package dev.backpackarena.client.mixin;

import dev.backpackarena.client.ScreenZones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ArenaMenuHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void backpackarena$hideHandBehindMenu(CallbackInfo ci) {
        if (ScreenZones.active(Minecraft.getInstance().screen)) ci.cancel();
    }
}
