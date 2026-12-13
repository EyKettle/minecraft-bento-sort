package io.github.eykettle.bentosort.deposit.whole.mixin;

import io.github.eykettle.bentosort.deposit.whole.ChestStockAccess;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChestBlockEntity.class)
public interface ChestStockAccessor extends ChestStockAccess {
    @Override
    @Invoker("getItems")
    NonNullList<ItemStack> bento$items();
}
