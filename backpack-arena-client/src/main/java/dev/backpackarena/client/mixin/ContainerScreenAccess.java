package dev.backpackarena.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Место и размер окна сундука на экране: зоны сервера считаются от его угла. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {

    @Accessor("leftPos")
    int backpackarena$leftPos();

    @Accessor("topPos")
    int backpackarena$topPos();

    @Accessor("imageWidth")
    int backpackarena$imageWidth();

    @Accessor("imageHeight")
    int backpackarena$imageHeight();
}
