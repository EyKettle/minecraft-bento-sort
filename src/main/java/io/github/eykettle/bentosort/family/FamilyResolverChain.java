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

    /** Starts with configured tags and table entries before the name fallback. */
    public static FamilyResolverChain defaultOrder(
            TagIndex tags, List<String> tagPrefixes, List<FamilyMembership> table) {
        List<FamilyResolver> resolvers = new ArrayList<>(3);
        if (!tagPrefixes.isEmpty()) {
            resolvers.add(new TagFamilyResolver(tags, tagPrefixes));
        }
        resolvers.add(FamilyResolver.table(table, tags));
        return withNameFallback(resolvers, tags);
    }

    /** Adds built-in families ahead of the registry-name guess, after explicit rules. */
    public static FamilyResolverChain withNameFallback(List<FamilyResolver> configured,
            TagIndex tags) {
        List<FamilyResolver> chain = new ArrayList<>(configured);
        chain.add(FamilyResolver.builtIns(tags));
        chain.add(FamilyResolver.byName());
        return new FamilyResolverChain(chain);
    }

    public Optional<FamilyId> resolve(ItemId item) {
        return resolve(item, new TagSnapshot());
    }

    public Optional<FamilyId> resolve(ItemId item, TagSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        for (FamilyResolver resolver : resolvers) {
            Optional<FamilyId> family = resolver.resolve(item, snapshot);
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
