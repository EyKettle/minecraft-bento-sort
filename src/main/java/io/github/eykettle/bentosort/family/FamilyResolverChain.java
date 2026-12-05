package io.github.eykettle.bentosort.family;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Decides the family of an item by consulting resolvers in a configured order.
 *
 * <p>The order is the whole configuration: the same item can land in a tag's
 * family or the family its name suggests, depending on which resolver is asked
 * first. A chain whose resolvers all decline leaves the item unresolved, and the
 * caller decides whether that is acceptable.
 */
public final class FamilyResolverChain {

    private final List<FamilyResolver> resolvers;

    public FamilyResolverChain(List<FamilyResolver> resolvers) {
        Objects.requireNonNull(resolvers, "resolvers");
        if (resolvers.isEmpty()) {
            throw new IllegalArgumentException("a chain needs at least one resolver");
        }
        this.resolvers = List.copyOf(resolvers);
    }

    /**
     * The order a fresh install uses: tags first, then the hand-written table,
     * then the name alone. The name resolver always answers, so the chain always
     * resolves.
     */
    public static FamilyResolverChain defaultOrder(
            TagIndex tags, List<String> tagPrefixes, List<FamilyMembership> table) {
        return new FamilyResolverChain(List.of(
                new TagFamilyResolver(tags, tagPrefixes),
                FamilyResolver.table(table),
                FamilyResolver.byName()));
    }

    public Optional<FamilyId> resolve(ItemId item) {
        for (FamilyResolver resolver : resolvers) {
            Optional<FamilyId> family = resolver.resolve(item);
            if (family.isPresent()) {
                return family;
            }
        }
        return Optional.empty();
    }

    public List<String> resolverKinds() {
        List<String> kinds = new ArrayList<>(resolvers.size());
        for (FamilyResolver resolver : resolvers) {
            kinds.add(resolver.kind());
        }
        return List.copyOf(kinds);
    }
}
