package io.github.eykettle.bentosort.fixtures;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.maps.MapId;

/** Real component values with local item prototypes, not a running world. */
public final class IdentityStacks {
    static {
        TestStacks.stack(TestStacks.IRON, 0);
    }

    private static final Holder<Item> MAP = Holder.direct(Items.FILLED_MAP,
            DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());

    public record CollisionValue(int value) {
        @Override
        public int hashCode() {
            return 7;
        }

        @Override
        public String toString() {
            return "same";
        }
    }

    public static final DataComponentType<CollisionValue> COLLISION =
            DataComponentType.<CollisionValue>builder()
                    .persistent(Codec.INT.xmap(CollisionValue::new, CollisionValue::value)).build();

    private IdentityStacks() {
    }

    public static ItemStack namedWithCost(boolean reverse, int count) {
        ItemStack stack = TestStacks.stack(TestStacks.IRON, count);
        if (reverse) {
            stack.set(DataComponents.REPAIR_COST, 9);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Trial"));
        } else {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Trial"));
            stack.set(DataComponents.REPAIR_COST, 9);
        }
        return stack;
    }

    public static ItemStack map(int id, int count) {
        ItemStack stack = new ItemStack(MAP, count);
        stack.set(DataComponents.MAP_ID, new MapId(id));
        return stack;
    }

    public static ItemStack collision(int value, int count) {
        ItemStack stack = TestStacks.stack(TestStacks.IRON, count);
        stack.set(COLLISION, new CollisionValue(value));
        return stack;
    }
}
