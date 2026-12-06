package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.plan.ItemGroups;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;

/**
 * Which of the game's category pages each item is on, read from the creative inventory.
 *
 * <p>The pages are the game's own classification, built from the same generators the
 * creative screen uses, so nothing here is a table copied out of the game and left to
 * drift. Two items on one page are two items a player looks for in one place, which is
 * the reason to fold them together.
 *
 * <p>A page reports nothing until the game has built it, and building is what the
 * creative screen does for itself. So the pages are built here before they are read,
 * against the feature set and registries of the world the player is actually in: a
 * player who joins a server with a different feature set gets pages built for that
 * server rather than the ones from the last one.
 */
final class ItemGroupPages implements ItemGroups {

    private final Supplier<World> world;

    private World builtFor;

    private Map<ItemId, Set<String>> pages = Map.of();

    /**
     * @param world the feature set and registries the pages are built against, which
     *              the client can only answer once a world is joined
     */
    ItemGroupPages(Supplier<World> world) {
        this.world = world;
    }

    @Override
    public Set<String> pagesOf(ItemId item) {
        refresh();
        return pages.getOrDefault(item, Set.of());
    }

    /**
     * Rebuilds the pages if the world they were built for is not the current one.
     *
     * <p>Compared part by part rather than as one object: the caller hands over a fresh
     * record each time, so identity would say "a new world" on every single lookup, and
     * the pages would be rebuilt once per item. The feature set and the registry
     * provider are the parts that change with the world; the operator flag is the
     * player's, and a player who is opped mid-session sees the operator page appear.
     */
    private void refresh() {
        World current = world.get();
        if (current == null || current.equals(builtFor)) {
            return;
        }
        CreativeModeTabs.tryRebuildTabContents(
                current.features(), current.operatorTab(), current.registries());
        builtFor = current;
        pages = read();
    }

    /**
     * Every page's items, each item under the page it was found on.
     *
     * <p>The pages come back in the game's own order, so the first page an item appears
     * on is the page a player would look for it under.
     */
    private static Map<ItemId, Set<String>> read() {
        Map<ItemId, Set<String>> found = new HashMap<>();
        for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
            String page = pageName(tab);
            for (ItemStack stack : tab.getDisplayItems()) {
                found.computeIfAbsent(itemOf(stack), key -> new LinkedHashSet<>()).add(page);
            }
        }
        return Map.copyOf(found);
    }

    private static ItemId itemOf(ItemStack stack) {
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new ItemId(key.getNamespace(), key.getPath());
    }

    /** The page's name, as the game registered it. */
    private static String pageName(CreativeModeTab tab) {
        Identifier id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return id == null ? tab.getDisplayName().getString() : id.toString();
    }

    /**
     * What the pages are built against, read once per call.
     *
     * @param features    the feature set the current world runs with
     * @param operatorTab whether the operator page is available to this player
     * @param registries  the registries the pages are built against
     */
    record World(FeatureFlagSet features, boolean operatorTab, HolderLookup.Provider registries) {
    }
}
