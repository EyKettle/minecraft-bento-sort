package io.github.eykettle.bentosort.deposit.whole.mixin;

import io.github.eykettle.bentosort.deposit.whole.NativeDepositProbe;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockEntity.class)
public abstract class NativeBlockPublishProbe {
    @WrapOperation(method = "setChanged()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/entity/BlockEntity;setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void bento$observePublication(Level level, BlockPos pos, BlockState state,
            Operation<Void> original) {
        NativeDepositProbe.publish((BlockEntity) (Object) this);
        original.call(level, pos, state);
    }
}
