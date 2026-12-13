package io.github.eykettle.bentosort.deposit.whole;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** Native list identity detects shared backing; stock writes still use Slot.set. */
public interface ChestStockAccess {
    NonNullList<ItemStack> bento$items();
}
