package dev.backpackarena.client.mixin;

import dev.backpackarena.lobby.CampSection;
import dev.backpackarena.client.ArenaMenuStyle;
import dev.backpackarena.client.ProfileCaptions;
import dev.backpackarena.client.ScreenZones;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Слоты, которые сервер просит спрятать (ряд кнопок хотбара — у игрока с модом они сверху экрана):
 * не рисуются и не наводятся, поэтому по ним нет ни подсказки, ни клика.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {

    @Shadow protected int topPos;
    @Unique private ArenaMenuStyle backpackarena$style = ArenaMenuStyle.DEFAULT;
    @Unique private boolean backpackarena$profileOverview;

    @Inject(method = "init", at = @At("RETURN"))
    private void backpackarena$centerCampPanel(CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        backpackarena$style = ArenaMenuStyle.of(screen);
        backpackarena$profileOverview = backpackarena$style == ArenaMenuStyle.PROFILE
                && screen.getTitle().getString().indexOf('\uE006') >= 0;
        if (backpackarena$style.isCampPanel()) {
            // Слоты, зоны и фон используют один угол окна. Высота окна для зон остаётся ванильной.
            topPos = (screen.height - CampSection.PANEL_HEIGHT) / 2;
        }
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void backpackarena$renderCampBackground(GuiGraphics graphics, int mouseX, int mouseY,
                                                       float tickDelta, CallbackInfo ci) {
        if (backpackarena$style.isCampPanel()) {
            // Ванильный фон размывает панораму и рисует подложку по полной высоте окна.
            backpackarena$style.renderScenery((Screen) (Object) this, graphics);
            ci.cancel();
        }
    }

    @Inject(method = "renderLabels", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;playerInventoryTitle:Lnet/minecraft/network/chat/Component;"),
            cancellable = true)
    private void backpackarena$hideInventoryLabel(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (backpackarena$profileOverview) ProfileCaptions.draw(graphics);
        if (ScreenZones.active((Screen) (Object) this)) ci.cancel();
    }

    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void backpackarena$hideSlot(GuiGraphics graphics, Slot slot, CallbackInfo ci) {
        if (ScreenZones.hidden((Screen) (Object) this, slot.index)) {
            ci.cancel();
        } else if (backpackarena$profileOverview && slot.index < 54) {
            graphics.pose().pushPose();
            ProfileCaptions.positionIcon(graphics, slot);
        }
    }

    @Inject(method = "renderSlot", at = @At("RETURN"))
    private void backpackarena$finishProfileIcon(GuiGraphics graphics, Slot slot, CallbackInfo ci) {
        if (backpackarena$profileOverview && slot.index < 54) graphics.pose().popPose();
    }

    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
    private void backpackarena$noHover(Slot slot, double mouseX, double mouseY, CallbackInfoReturnable<Boolean> cir) {
        if (ScreenZones.hidden((Screen) (Object) this, slot.index)) cir.setReturnValue(false);
    }
}
