package io.github.eykettle.bentosort.stacks;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;

/** Captures game stack identity without exporting mutable stacks to the pure core. */
public final class GameStacks {

    private GameStacks() {
    }

    public static StackKey keyOf(ItemStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("an empty slot has no stack kind");
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            throw new IllegalArgumentException("the stack's item is not registered");
        }
        return new StackKey(new ItemId(id.getNamespace(), id.getPath()), new Components(stack));
    }

    public static int maxStackSize(StackKey kind) {
        if (!(kind.variant() instanceof Components components)) {
            throw new IllegalArgumentException("a game stack limit needs a captured game kind");
        }
        return components.snapshot.getMaxStackSize();
    }

    /** The backing container can clamp a write below the slot's advertised limit. */
    public static int slotLimit(Slot slot, ItemStack stack) {
        int limit = Math.min(slot.getMaxStackSize(stack), slot.container.getMaxStackSize(stack));
        return Math.min(stack.getMaxStackSize(), limit);
    }

    public static boolean isBundle(StackKey kind) {
        return kind.variant() instanceof Components components
                && components.snapshot.getItem() instanceof BundleItem;
    }

    private static final class Components implements StackKey.Variant {
        private final ItemStack snapshot;
        private final int hash;
        private final String description;
        private final boolean plain;

        private Components(ItemStack input) {
            // Copy-on-write keeps subsequent component edits out of this operation's key.
            snapshot = input.copyWithCount(1);
            hash = ItemStack.hashItemAndComponents(snapshot);
            plain = snapshot.getComponentsPatch().isEmpty();
            description = snapshot.getComponentsPatch().toString();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Components that
                    && ItemStack.isSameItemSameComponents(snapshot, that.snapshot);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean isPlain() {
            return plain;
        }

        @Override
        public String description() {
            return description;
        }
    }
}
