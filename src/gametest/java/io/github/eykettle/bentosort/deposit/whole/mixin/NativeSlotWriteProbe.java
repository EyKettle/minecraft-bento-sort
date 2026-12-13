package io.github.eykettle.bentosort.deposit.whole.mixin;

import io.github.eykettle.bentosort.deposit.whole.NativeDepositProbe;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.item.ItemStack;

@Mixin(Slot.class)
public abstract class NativeSlotWriteProbe {
    @Inject(method = "set(Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"))
    private void bento$observeWrite(ItemStack stack, CallbackInfo callback) {
        NativeDepositProbe.write((Slot) (Object) this);
    }
}
