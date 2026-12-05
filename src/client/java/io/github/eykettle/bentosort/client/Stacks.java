package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;

/**
 * Reads the game's stacks as the layout core's own values, and back again.
 *
 * <p>Two stacks merge in game when the item is the same and every component
 * matches. {@link StackKey} has to carry exactly that distinction, so the variant
 * is the component patch's own {@code toString}: equal patches print equal text,
 * and two patches that print differently are two stacks the game keeps apart.
 *
 * <p>Nothing here is cached. A stack's components change as it is damaged or
 * renamed, and a cache keyed on the stack would answer from a state the game has
 * already left.
 */
final class Stacks {

    private Stacks() {
    }

    /** The family core's name for a registry item. */
    static ItemId itemIdOf(ItemStack stack) {
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new ItemId(key.getNamespace(), key.getPath());
    }

    /**
     * The layout core's name for this stack: the item plus everything the game
     * compares before it merges two stacks.
     */
    static StackKey keyOf(ItemStack stack) {
        String patch = stack.getComponentsPatch().toString();
        return new StackKey(itemIdOf(stack), patch.isEmpty() ? "" : patch);
    }

    /** How many of this stack fit in one cell. */
    static int maxStackSizeOf(ItemStack stack) {
        return stack.getMaxStackSize();
    }

    /**
     * The tags this stack's item belongs to, as {@code namespace:path} strings.
     *
     * <p>Only tag names are read. Which of them names a family is the resolver
     * chain's business, not this file's.
     */
    static Set<String> tagsOf(ItemId item) {
        Identifier id = Identifier.fromNamespaceAndPath(item.namespace(), item.path());
        return BuiltInRegistries.ITEM.get(id)
                .map(holder -> holder.tags().map(Stacks::tagName)
                        .collect(Collectors.toUnmodifiableSet()))
                .orElseGet(Set::of);
    }

    private static String tagName(TagKey<?> tag) {
        Identifier location = tag.location();
        return (location.getNamespace() + ":" + location.getPath()).toLowerCase(Locale.ROOT);
    }
}
