package io.github.eykettle.bentosort.family;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FamilyResolverChainTest {

    private static final List<String> PREFIXES = List.of("c:ingots/", "c:nuggets/", "c:storage_blocks/");

    private static final TagIndex IRON_TAGS = item -> switch (item.path()) {
        case "iron_ingot" -> Set.of("c:ingots/iron", "minecraft:beacon_payment_items");
        case "iron_nugget" -> Set.of("c:nuggets/iron");
        case "iron_block" -> Set.of("c:storage_blocks/iron", "minecraft:beacon_payment_items");
        case "gold_ingot" -> Set.of("c:ingots/gold");
        default -> Set.of();
    };

    @Test
    void tagsDecideBeforeTheHandWrittenTable() {
        List<FamilyMembership> table = List.of(
                new FamilyMembership(ItemId.parse("minecraft:iron_ingot"), FamilyId.of("metal")));
        FamilyResolverChain chain = FamilyResolverChain.defaultOrder(IRON_TAGS, PREFIXES, table);

        assertEquals(Optional.of(FamilyId.of("iron")),
                chain.resolve(ItemId.parse("minecraft:iron_ingot")));
    }

    @Test
    void theHandWrittenTableDecidesItemsNoTagNames() {
        List<FamilyMembership> table = List.of(
                new FamilyMembership(ItemId.parse("minecraft:redstone"), FamilyId.of("redstone")));
        FamilyResolverChain chain = FamilyResolverChain.defaultOrder(IRON_TAGS, PREFIXES, table);

        assertEquals(Optional.of(FamilyId.of("redstone")),
                chain.resolve(ItemId.parse("minecraft:redstone")));
    }

    @Test
    void theNameDecidesWhateverNothingElseClaims() {
        FamilyResolverChain chain = FamilyResolverChain.defaultOrder(IRON_TAGS, PREFIXES, List.of());

        assertEquals(Optional.of(FamilyId.of("minecraft:stick")),
                chain.resolve(ItemId.parse("minecraft:stick")));
    }

    @Test
    void aChainWithATagResolverAlwaysResolves() {
        FamilyResolverChain chain = FamilyResolverChain.defaultOrder(IRON_TAGS, PREFIXES, List.of());

        for (String name : List.of("minecraft:dirt", "minecraft:oak_log", "mod:weird_thing")) {
            assertTrue(chain.resolve(ItemId.parse(name)).isPresent(), name);
        }
    }

    @Test
    void resolverOrderIsVisible() {
        FamilyResolverChain chain = FamilyResolverChain.defaultOrder(IRON_TAGS, PREFIXES, List.of());

        assertEquals(List.of("tag", "table", "built-in", "name"), chain.resolverKinds());
    }

    @Test
    void reorderingTheChainChangesTheFamily() {
        FamilyResolverChain tableFirst = new FamilyResolverChain(List.of(
                FamilyResolver.table(List.of(new FamilyMembership(
                        ItemId.parse("minecraft:iron_ingot"), FamilyId.of("metals"))), IRON_TAGS),
                FamilyResolver.byName()));

        assertEquals(Optional.of(FamilyId.of("metals")),
                tableFirst.resolve(ItemId.parse("minecraft:iron_ingot")));
    }

    @Test
    void firstMatchingPrefixWinsSoTheFamilyIsStable() {
        TagIndex ambiguous = item -> Set.of("c:nuggets/iron", "c:ingots/iron");
        FamilyResolver resolver = new TagFamilyResolver(ambiguous, PREFIXES);

        assertEquals(Optional.of(FamilyId.of("iron")),
                resolver.resolve(ItemId.parse("minecraft:iron_ingot")));
    }

    @Test
    void anItemWithoutQualifyingTagsIsLeftToTheNextResolver() {
        TagIndex empty = item -> Set.of("minecraft:beacon_payment_items");
        FamilyResolver resolver = new TagFamilyResolver(empty, PREFIXES);

        assertEquals(Optional.empty(), resolver.resolve(ItemId.parse("minecraft:iron_ingot")));
    }

    @Test
    void theNameDerivedFamilyGroupsVanillaFormsOfOneMaterial() {
        Map<String, String> families = new java.util.LinkedHashMap<>();
        for (String path : List.of("iron_block", "iron_ingot", "iron_nugget", "iron_bars")) {
            families.put(path, ItemId.parse("minecraft:" + path).nameDerivedFamily());
        }

        assertEquals(Set.of("minecraft:iron"), Set.copyOf(families.values()));
    }

    @Test
    void aSingleWordNameIsItsOwnFamily() {
        assertEquals("minecraft:dirt", ItemId.parse("minecraft:dirt").nameDerivedFamily());
    }

    @Test
    void idsDefaultToTheMinecraftNamespace() {
        assertEquals(new ItemId("minecraft", "iron_ingot"), ItemId.parse("iron_ingot"));
    }

    @Test
    void aChainNeedsAResolver() {
        assertThrows(IllegalArgumentException.class, () -> new FamilyResolverChain(List.of()));
    }

    @Test
    void aTagResolverNeedsAPrefix() {
        assertThrows(IllegalArgumentException.class, () -> new TagFamilyResolver(IRON_TAGS, List.of()));
    }
}
