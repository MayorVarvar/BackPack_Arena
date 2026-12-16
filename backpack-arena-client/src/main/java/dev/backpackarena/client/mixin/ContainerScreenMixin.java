package dev.backpackarena.client.mixin;

import dev.backpackarena.client.ScreenZones;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Shadow @Final private int containerRows;

    // Вторая часть generic_54 содержит только инвентарь игрока и хотбар.
    @ModifyArg(method = "renderBg", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V"), index = 7)
    private int backpackarena$inventoryHeight(int originalHeight) {
        return ScreenZones.inventoryBackgroundHeight((Screen) (Object) this, containerRows, originalHeight);
    }
}
