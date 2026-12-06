package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.ItemId;
import java.util.Set;

/**
 * Which of the game's own categories each item is shown under.
 *
 * <p>The game already sorts every item into one page of the creative inventory —
 * building blocks, natural blocks, food, tools — and publishes that listing. It is
 * the closest thing there is to "what kind of thing is this" without opening a mod's
 * own tables, and two items on one page are two items a player looks for in one
 * place.
 *
 * <p>The pages cover what the game ships and nothing else: a mod's item is on a page
 * only if its author put it there, so an item on no page falls back to its family
 * rather than to a category invented here.
 */
@FunctionalInterface
public interface ItemGroups {

    /** Nothing is on any page, for callers that never ask. */
    ItemGroups NONE = item -> Set.of();

    /**
     * The pages this item is shown under, by the page's own name.
     *
     * <p>Usually one. A door is a building block and a redstone component both, and
     * the caller takes the first page in the game's order, which is the one a player
     * would look for it under.
     *
     * @param item the item to place
     */
    Set<String> pagesOf(ItemId item);
}
