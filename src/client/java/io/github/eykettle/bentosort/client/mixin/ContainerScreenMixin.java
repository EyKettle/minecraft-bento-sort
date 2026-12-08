package io.github.eykettle.bentosort.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.eykettle.bentosort.client.Deposits;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenMixin {

    @WrapOperation(
            method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;"
                    + "handleContainerInput(IIILnet/minecraft/world/inventory/ContainerInput;"
                    + "Lnet/minecraft/world/entity/player/Player;)V"), require = 1)
    private void bentoSort$quickMove(MultiPlayerGameMode gameMode, int menuId, int slotId,
            int button, ContainerInput input, Player player, Operation<Void> original,
            @Local(argsOnly = true) Slot source) {
        if (input == ContainerInput.QUICK_MOVE && button == AbstractContainerMenu.CONTAINER_CLICK_PRIMARY
                && source != null && source.index == slotId) {
            Deposits.quickMove((AbstractContainerScreen<?>) (Object) this, source,
                    () -> original.call(gameMode, menuId, slotId, button, input, player));
        } else {
            original.call(gameMode, menuId, slotId, button, input, player);
        }
    }
}
