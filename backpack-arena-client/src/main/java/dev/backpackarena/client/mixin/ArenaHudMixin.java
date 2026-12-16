package dev.backpackarena.client.mixin;

import dev.backpackarena.client.CombatOverlay;
import dev.backpackarena.client.InventoryAccess;
import dev.backpackarena.client.ArenaMenuStyle;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** В мире сохраняем обычные показатели игрока, а на арене даём место боевому интерфейсу. */
@Mixin(Gui.class)
public abstract class ArenaHudMixin {
    @Unique private static final ResourceLocation BACKPACKARENA_BAR =
            ResourceLocation.parse("backpackarena_client:inventory/hotbar");
    @Unique private static final ResourceLocation BACKPACKARENA_SELECTION =
            ResourceLocation.parse("backpackarena_client:inventory/selected");

    @Inject(method = "renderChat", at = @At("HEAD"))
    private void backpackarena$liftChat(GuiGraphics graphics, DeltaTracker ticks, CallbackInfo ci) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, -dev.backpackarena.client.CombatOverlay.chatLift(), 0);
    }

    @Inject(method = "renderChat", at = @At("RETURN"))
    private void backpackarena$restoreChat(GuiGraphics graphics, DeltaTracker ticks, CallbackInfo ci) {
        graphics.pose().popPose();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void backpackarena$combatPanels(GuiGraphics graphics, DeltaTracker ticks, CallbackInfo ci) {
        dev.backpackarena.client.CombatOverlay.render(graphics);
    }

    @Inject(method = {"renderHotbarAndDecorations", "renderExperienceLevel"}, at = @At("HEAD"), cancellable = true)
    private void backpackarena$hideVanillaHud(GuiGraphics graphics, DeltaTracker ticks, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (CombatOverlay.active() || client.screen != null && ArenaMenuStyle.of(client.screen) != ArenaMenuStyle.DEFAULT) {
            ci.cancel();
        }
    }

    @ModifyArg(method = "renderItemHotbar", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private ResourceLocation backpackarena$hotbar(ResourceLocation sprite) {
        if (!InventoryAccess.enabled(Minecraft.getInstance()) || !"minecraft".equals(sprite.getNamespace())) return sprite;
        return switch (sprite.getPath()) {
            case "hud/hotbar" -> BACKPACKARENA_BAR;
            case "hud/hotbar_selection" -> BACKPACKARENA_SELECTION;
            default -> sprite;
        };
    }
}
