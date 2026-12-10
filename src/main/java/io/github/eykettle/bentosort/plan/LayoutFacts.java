package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.family.TagGroups;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.family.TagSnapshot;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Classification shared by the planning steps of one operation, not by settings. */
public final class LayoutFacts {

    private final FamilyResolverChain resolvers;
    private final FamilyOrder order;
    private final TagIndex tagSource;
    private final List<String> prefixes;
    private final ItemGroups pages;
    private final TagSnapshot tags = new TagSnapshot();
    private final Map<ItemId, Optional<Family>> families = new HashMap<>();
    private final Map<ItemId, Optional<String>> tightGroups = new HashMap<>();
    private final Map<CompressionLevel, Map<StackKey, Optional<GroupKey>>> groups =
            new EnumMap<>(CompressionLevel.class);

    LayoutFacts(FamilyResolverChain resolvers, FamilyOrder order, TagIndex tagSource,
            List<String> prefixes, ItemGroups pages) {
        this.resolvers = Objects.requireNonNull(resolvers, "resolvers");
        this.order = Objects.requireNonNull(order, "order");
        this.tagSource = Objects.requireNonNull(tagSource, "tagSource");
        this.prefixes = List.copyOf(prefixes);
        this.pages = Objects.requireNonNull(pages, "pages");
    }

    private Optional<Family> family(ItemId item) {
        return families.computeIfAbsent(item, key -> resolvers.resolve(key, tags)
                .map(id -> new Family(id, order.indexOf(id))));
    }

    Optional<FamilyId> familyOf(ItemId item) {
        return family(item).map(Family::id);
    }

    int orderOf(ItemId item) {
        return family(item).orElseThrow().order();
    }

    /** Unmatched movable contents have no layout, rather than an invented family. */
    public List<ItemId> unresolvedIn(List<ItemStackSpec> contents) {
        return contents.stream().map(ItemStackSpec::item).distinct()
                .filter(item -> family(item).isEmpty())
                .sorted(Comparator.comparing(ItemId::toString)).toList();
    }

    public Optional<GroupKey> groupKeyOf(StackKey stack, CompressionLevel level) {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(level, "level");
        return groups.computeIfAbsent(level, ignored -> new HashMap<>())
                .computeIfAbsent(stack, key -> family(key.item()).map(family -> switch (level) {
                    case SEPARATE -> GroupKey.stack(key);
                    case FAMILY -> GroupKey.shared(family.id().toString());
                    case TAG_GROUP -> GroupKey.shared(tightGroupOf(key.item())
                            .orElse(family.id().toString()));
                }));
    }

    private Optional<String> tightGroupOf(ItemId item) {
        return tightGroups.computeIfAbsent(item, key -> {
            Optional<String> tag = prefixes.isEmpty() ? Optional.empty()
                    : TagGroups.firstGroup(tags.tagsOf(tagSource, key), prefixes);
            return tag.or(() -> pages.pagesOf(key).stream().findFirst());
        });
    }

    private record Family(FamilyId id, int order) {
    }
}
