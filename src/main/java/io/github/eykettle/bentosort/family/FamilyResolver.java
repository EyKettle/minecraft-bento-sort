package io.github.eykettle.bentosort.family;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * One way of deciding which family an item belongs to. Resolvers are consulted
 * in a configured order, and the first that answers decides.
 */
public interface FamilyResolver {

    /** The family this item belongs to, or empty when this resolver has no say. */
    Optional<FamilyId> resolve(ItemId item);

    /** A human-readable kind for diagnostics, e.g. {@code tag}. */
    String kind();

    /** The first matching member owns the item, using its current tags. */
    static FamilyResolver table(List<FamilyMembership> entries, TagIndex tags) {
        return matchingTable(entries, tags, "table");
    }

    static FamilyResolver builtIns(TagIndex tags) {
        return matchingTable(BuiltInFamilies.MEMBERS, tags, "built-in");
    }

    private static FamilyResolver matchingTable(List<FamilyMembership> entries, TagIndex tags,
            String kind) {
        List<FamilyMembership> snapshot = List.copyOf(entries);
        boolean needsTags = snapshot.stream().anyMatch(entry -> entry.member().isTag());
        return new FamilyResolver() {
            @Override
            public Optional<FamilyId> resolve(ItemId item) {
                Set<String> itemTags = needsTags ? tags.tagsOf(item) : Set.of();
                return snapshot.stream()
                        .filter(entry -> entry.member().matches(item, itemTags))
                        .map(FamilyMembership::family)
                        .findFirst();
            }

            @Override
            public String kind() {
                return kind;
            }
        };
    }

    /**
     * A resolver that answers from the name alone, grouping every item that
     * shares a material word. It always answers, so it belongs last.
     */
    static FamilyResolver byName() {
        return new FamilyResolver() {
            @Override
            public Optional<FamilyId> resolve(ItemId item) {
                return Optional.of(FamilyId.of(item.nameDerivedFamily()));
            }

            @Override
            public String kind() {
                return "name";
            }
        };
    }
}
