package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyResolver;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.family.TagFamilyResolver;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class LayoutFactsTest {

    private static final StackKey STONE = StackKey.parse("stone");
    private static final StackKey NAMED_STONE = new StackKey(STONE.item(), "different");

    private static LayoutSettings settings(FamilyResolverChain families, TagIndex tags,
            List<String> prefixes, ItemGroups pages) {
        return new LayoutSettings(families, FamilyOrder.empty(), tags, prefixes,
                RegionWidthPolicy.GREEDY, CompactMode.AUTO, pages, false,
                DepositMode.OFF, true);
    }

    private static LayoutFacts facts(LayoutSettings settings) {
        return settings.plannerFor(new ContainerShape(9, 3)).beginOperation();
    }

    @Test
    void familyFallbackAndAllGroupLevelsReadOneValuePerItemId() {
        AtomicInteger reads = new AtomicInteger();
        TagIndex source = item -> {
            reads.incrementAndGet();
            return Set.of("c:material/metals");
        };
        LayoutFacts facts = facts(settings(FamilyResolverChain.defaultOrder(source,
                List.of("c:family/"), List.of()), source, List.of("c:material/"),
                item -> { throw new AssertionError("a matching tag must precede pages"); }));
        List<ItemStackSpec> contents = List.of(new ItemStackSpec(STONE, 63, 64),
                new ItemStackSpec(NAMED_STONE, 1, 64));
        assertTrue(facts.unresolvedIn(contents).isEmpty());

        assertNotEquals(facts.groupKeyOf(STONE, CompressionLevel.SEPARATE),
                facts.groupKeyOf(NAMED_STONE, CompressionLevel.SEPARATE));
        assertEquals(facts.groupKeyOf(STONE, CompressionLevel.FAMILY),
                facts.groupKeyOf(NAMED_STONE, CompressionLevel.FAMILY));
        assertEquals(GroupKey.shared("metals"),
                facts.groupKeyOf(STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertEquals(GroupKey.shared("metals"),
                facts.groupKeyOf(NAMED_STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertTrue(facts.unresolvedIn(contents).isEmpty());
        assertEquals(1, reads.get());
    }

    @Test
    void groupingUsesTheFamilyReadEvenIfTheLiveTagsChangeThenNextOperationUpdates() {
        AtomicReference<Set<String>> live = new AtomicReference<>(Set.of("c:group/old"));
        AtomicInteger reads = new AtomicInteger();
        TagIndex source = item -> {
            reads.incrementAndGet();
            return live.get();
        };
        LayoutSettings settings = settings(FamilyResolverChain.defaultOrder(source,
                List.of("c:family/"), List.of()), source, List.of("c:group/"), ItemGroups.NONE);
        LayoutFacts first = facts(settings);
        assertTrue(first.groupKeyOf(STONE, CompressionLevel.SEPARATE).isPresent());
        live.set(Set.of("c:group/new"));

        assertEquals(GroupKey.shared("old"),
                first.groupKeyOf(STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertEquals(1, reads.get());
        assertEquals(GroupKey.shared("new"),
                facts(settings).groupKeyOf(STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertEquals(2, reads.get());
    }

    @Test
    void threeCompressionPassesResolveEachFamilyAndRequiredTagsOnce() {
        Map<ItemId, Integer> familiesRead = new HashMap<>();
        Map<ItemId, Integer> tagsRead = new HashMap<>();
        FamilyResolver resolver = new FamilyResolver() {
            @Override
            public Optional<FamilyId> resolve(ItemId item) {
                familiesRead.merge(item, 1, Integer::sum);
                return Optional.of(FamilyId.of(item.path()));
            }

            @Override
            public String kind() {
                return "counting";
            }
        };
        TagIndex source = item -> {
            tagsRead.merge(item, 1, Integer::sum);
            return Set.of("c:group/metals");
        };
        LayoutSettings settings = settings(new FamilyResolverChain(List.of(resolver)),
                source, List.of("c:group/"), ItemGroups.NONE);
        List<ItemStackSpec> contents = List.of(ItemStackSpec.of(ItemId.parse("a"), 1, 64),
                ItemStackSpec.of(ItemId.parse("b"), 1, 64),
                ItemStackSpec.of(ItemId.parse("c"), 1, 64));
        var layout = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                settings.plannerFor(new ContainerShape(3, 2)).arrange(contents));

        assertEquals(CompressionLevel.TAG_GROUP, layout.level());
        assertEquals(1, layout.placement().occupiedRegionCount());
        Map<ItemId, Integer> once = Map.of(ItemId.parse("a"), 1,
                ItemId.parse("b"), 1, ItemId.parse("c"), 1);
        assertEquals(once, familiesRead);
        assertEquals(once, tagsRead);
    }

    @Test
    void pagesAreLazyAndReadOnceWithoutUnnecessaryTagReads() {
        TagIndex unusedTags = item -> { throw new AssertionError("no tag prefix needs a read"); };
        AtomicInteger pagesRead = new AtomicInteger();
        ItemGroups pages = item -> {
            pagesRead.incrementAndGet();
            return new LinkedHashSet<>(List.of("page:first", "page:last"));
        };
        LayoutFacts facts = facts(settings(new FamilyResolverChain(List.of(FamilyResolver.byName())),
                unusedTags, List.of(), pages));
        assertTrue(facts.groupKeyOf(STONE, CompressionLevel.SEPARATE).isPresent());
        assertTrue(facts.groupKeyOf(STONE, CompressionLevel.FAMILY).isPresent());
        assertEquals(0, pagesRead.get());

        assertEquals(GroupKey.shared("page:first"),
                facts.groupKeyOf(STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertEquals(GroupKey.shared("page:first"),
                facts.groupKeyOf(NAMED_STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertEquals(1, pagesRead.get());
    }

    @Test
    void familyAndGroupingKeepTheirDifferentOriginalSources() {
        AtomicInteger familyReads = new AtomicInteger();
        AtomicInteger groupReads = new AtomicInteger();
        TagIndex families = item -> {
            familyReads.incrementAndGet();
            return Set.of("c:family/iron");
        };
        TagIndex groups = item -> {
            groupReads.incrementAndGet();
            return Set.of("c:group/metals");
        };
        var chain = new FamilyResolverChain(List.of(new TagFamilyResolver(families,
                List.of("c:family/"))));
        LayoutFacts facts = facts(settings(chain, groups, List.of("c:group/"), ItemGroups.NONE));

        assertEquals(GroupKey.shared("iron"),
                facts.groupKeyOf(STONE, CompressionLevel.FAMILY).orElseThrow());
        assertEquals(GroupKey.shared("metals"),
                facts.groupKeyOf(STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        assertEquals(1, familyReads.get());
        assertEquals(1, groupReads.get());
    }

    @Test
    void familyAndTightGroupingShareTheStableCompleteTagRule() {
        for (List<String> order : List.of(
                List.of("c:ingots/metals", "c:ingots/iron"),
                List.of("c:ingots/iron", "c:ingots/metals"))) {
            TagIndex source = item -> new LinkedHashSet<>(order);
            LayoutFacts facts = facts(settings(FamilyResolverChain.defaultOrder(source,
                    List.of("c:ingots/"), List.of()), source, List.of("c:ingots/"), ItemGroups.NONE));
            assertEquals(FamilyId.of("iron"), facts.familyOf(STONE.item()).orElseThrow());
            assertEquals(GroupKey.shared("iron"),
                    facts.groupKeyOf(STONE, CompressionLevel.TAG_GROUP).orElseThrow());
        }
    }
}
