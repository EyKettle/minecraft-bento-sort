package io.github.eykettle.bentosort.fixtures;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Item stacks with local prototypes; no world or global component rebinding is needed. */
public final class TestStacks {

    static {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final DataComponentMap STACKABLE = DataComponentMap.builder()
            .set(DataComponents.MAX_STACK_SIZE, 64).build();

    public static final Holder<Item> IRON = Holder.direct(Items.IRON_INGOT, STACKABLE);
    public static final Holder<Item> GOLD = Holder.direct(Items.GOLD_INGOT, STACKABLE);
    public static final Holder<Item> STONE = Holder.direct(Items.STONE, STACKABLE);

    private TestStacks() {
    }

    public static ItemStack stack(Holder<Item> item, int count) {
        return count == 0 ? ItemStack.EMPTY : new ItemStack(item, count);
    }
}
