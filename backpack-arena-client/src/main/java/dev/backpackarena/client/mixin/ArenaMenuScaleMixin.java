package dev.backpackarena.client.mixin;

import com.mojang.blaze3d.platform.Window;
import dev.backpackarena.client.ArenaMenuStyle;
import dev.backpackarena.client.InventoryAccess;
import dev.backpackarena.client.CombatJournalScreen;
import dev.backpackarena.client.MenuCatalogueScreen;
import dev.backpackarena.client.RoundResultsScreen;
import dev.backpackarena.client.TacticsScreen;
import dev.backpackarena.client.RunSummaryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Масштаб подбирается для открытого меню, а при выходе возвращается настройка игрока. */
@Mixin(Minecraft.class)
public abstract class ArenaMenuScaleMixin {
    @Unique private ArenaMenuStyle backpackarena$menu = ArenaMenuStyle.DEFAULT;

    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen backpackarena$arenaScreen(Screen next) {
        Screen screen = InventoryAccess.replace(next);
        screen = TacticsScreen.replace(screen);
        screen = RoundResultsScreen.replace(screen);
        screen = MenuCatalogueScreen.replace(screen);
        screen = CombatJournalScreen.replace(screen);
        return RunSummaryScreen.replace(screen);
    }

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void backpackarena$fitScreen(Screen next, CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        ArenaMenuStyle menu = ArenaMenuStyle.of(client.screen);
        if (menu == backpackarena$menu) return;
        backpackarena$menu = menu;
        Window window = client.getWindow();
        double vanilla = window.calculateScale(client.options.guiScale().get(), client.isEnforceUnicode());
        if (window.getGuiScale() != backpackarena$scale(vanilla)) client.resizeDisplay();
    }

    @ModifyArg(method = "resizeDisplay", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;setGuiScale(D)V"), index = 0)
    private double backpackarena$scale(double vanilla) {
        Window window = ((Minecraft) (Object) this).getWindow();
        return backpackarena$menu.guiScale(window, vanilla);
    }
}

