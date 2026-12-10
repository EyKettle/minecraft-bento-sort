package io.github.eykettle.bentosort.family;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Read-once tag values from each original source during one operation. */
public final class TagSnapshot {

    // Different sources can deliberately describe the same item differently.
    private final Map<TagIndex, Map<ItemId, Set<String>>> sources = new IdentityHashMap<>();

    public Set<String> tagsOf(TagIndex source, ItemId item) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(item, "item");
        return sources.computeIfAbsent(source, ignored -> new HashMap<>())
                .computeIfAbsent(item, key -> Set.copyOf(source.tagsOf(key)));
    }
}
