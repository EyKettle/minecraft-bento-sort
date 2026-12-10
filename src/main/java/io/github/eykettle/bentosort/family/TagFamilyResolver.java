package io.github.eykettle.bentosort.family;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A resolver that groups items by the tags the game reports for them.
 *
 * <p>An item usually carries many tags; only some of them name a material. The
 * configured {@code tagPrefixes} pick those out — for example {@code c:ingots}
 * and {@code c:nuggets} both start with a prefix the owner lists — and the part
 * after the prefix becomes the family. When several of an item's tags qualify,
 * the first matching prefix in configured order wins. Within it, complete tag IDs
 * decide the stable match rather than the set's enumeration order.
 */
public final class TagFamilyResolver implements FamilyResolver {

    private final TagIndex tags;
    private final List<String> tagPrefixes;

    public TagFamilyResolver(TagIndex tags, List<String> tagPrefixes) {
        this.tags = tags;
        if (tagPrefixes.isEmpty()) {
            throw new IllegalArgumentException("at least one tag prefix is required");
        }
        this.tagPrefixes = List.copyOf(tagPrefixes);
    }

    @Override
    public Optional<FamilyId> resolve(ItemId item) {
        return familyOf(tags.tagsOf(item));
    }

    @Override
    public Optional<FamilyId> resolve(ItemId item, TagSnapshot snapshot) {
        return familyOf(snapshot.tagsOf(tags, item));
    }

    private Optional<FamilyId> familyOf(Set<String> itemTags) {
        return TagGroups.firstGroup(itemTags, tagPrefixes).map(FamilyId::of);
    }

    @Override
    public String kind() {
        return "tag";
    }
}
