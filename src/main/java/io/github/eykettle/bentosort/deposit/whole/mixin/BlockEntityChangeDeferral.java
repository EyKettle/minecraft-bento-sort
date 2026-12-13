package io.github.eykettle.bentosort.deposit.whole.mixin;

import io.github.eykettle.bentosort.deposit.whole.BlockEntityChangeAccess;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Loaded by the test mod; unrelated native notifications are untouched. */
@Mixin(BlockEntity.class)
public abstract class BlockEntityChangeDeferral implements BlockEntityChangeAccess {
    @Inject(method = "setChanged()V", at = @At("HEAD"), cancellable = true)
    private void bento$deferOwnedChange(CallbackInfo callback) {
        if (BlockEntityChangeAccess.defer((BlockEntity) (Object) this)) {
            callback.cancel();
        }
    }
}
