package io.github.eykettle.bentosort.family;

import java.util.List;
import java.util.Optional;

/**
 * One way of deciding which family an item belongs to. Resolvers are consulted
 * in a configured order, and the first that answers decides.
 */
public interface FamilyResolver {

    /** The family this item belongs to, or empty when this resolver has no say. */
    Optional<FamilyId> resolve(ItemId item);

    /** A human-readable kind for diagnostics, e.g. {@code tag}. */
    String kind();

    /**
     * A resolver that answers from a fixed table of item-to-family entries, used
     * for items the game's own data does not group.
     */
    static FamilyResolver table(List<FamilyMembership> entries) {
        List<FamilyMembership> snapshot = List.copyOf(entries);
        return new FamilyResolver() {
            @Override
            public Optional<FamilyId> resolve(ItemId item) {
                return snapshot.stream()
                        .filter(entry -> entry.item().equals(item))
                        .map(FamilyMembership::family)
                        .findFirst();
            }

            @Override
            public String kind() {
                return "table";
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
