package dev.backpackarena.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.backpackarena.client.ArenaInventoryScreen;
import dev.backpackarena.client.InventoryLayout;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Сдвигаем только экранные координаты. Сам Slot разделяют игра, сетевой код и другие окна. */
@Mixin(AbstractContainerScreen.class)
public abstract class InventorySlotsMixin {
    @WrapOperation(method = {"render", "renderSlot", "renderSlotHighlightBack", "renderSlotHighlightFront",
            "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/inventory/Slot;x:I"))
    private int backpackarena$inventoryX(Slot slot, Operation<Integer> vanilla) {
        if ((Object) this instanceof ArenaInventoryScreen) {
            var point = InventoryLayout.slot(slot.index);
            if (point != null) return point.x();
        }
        return vanilla.call(slot);
    }

    @WrapOperation(method = {"render", "renderSlot", "renderSlotHighlightBack", "renderSlotHighlightFront",
            "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/inventory/Slot;y:I"))
    private int backpackarena$inventoryY(Slot slot, Operation<Integer> vanilla) {
        if ((Object) this instanceof ArenaInventoryScreen) {
            var point = InventoryLayout.slot(slot.index);
            if (point != null) return point.y();
        }
        return vanilla.call(slot);
    }
}
