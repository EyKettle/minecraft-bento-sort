package io.github.eykettle.bentosort.family;

import java.util.Set;

/**
 * Answers which tags an item carries. The game owns this data; the layout core
 * only asks, so tag membership stays a supply the mod fills from the running
 * game rather than something the core has to know.
 */
@FunctionalInterface
public interface TagIndex {

    /** The tags {@code item} is a member of, as tag ids like {@code c:ingots}. */
    Set<String> tagsOf(ItemId item);
}
