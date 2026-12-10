package io.github.eykettle.bentosort.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.ItemStackSpec;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class BuiltInFamiliesTest {

    private static final TagIndex MAPS = item -> Set.of("filled_map", "buried_treasure_map",
            "abandoned_camp_map").contains(item.path()) ? Set.of("minecraft:clonable_maps") : Set.of();

    @Test
    void blankAndExplorationMapsShareAFamilyWithoutMergingTheirStacks() {
        var settings = LayoutConfig.defaults().withCompact(CompactMode.FAMILY)
                .toSettings(MAPS, ItemGroups.NONE);
        var stacks = List.of(new ItemStackSpec(StackKey.parse("map"), 1, 64),
                new ItemStackSpec(new StackKey(ItemId.parse("filled_map"), "map id 42"), 1, 64),
                new ItemStackSpec(StackKey.parse("buried_treasure_map"), 1, 64));
        var result = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                settings.plannerFor(new ContainerShape(3, 2)).arrange(stacks)).placement();
        assertTrue(result.fits());
        assertEquals(1, result.occupiedRegionCount());
        assertEquals(Set.copyOf(stacks), Set.copyOf(result.contents().getFirst().fills().stream()
                .map(fill -> fill.item()).toList()));
        assertEquals(family(settings.families(), "map"),
                family(settings.families(), "abandoned_camp_map"));
    }

    @Test
    void functionalWorkstationsShareAFamilyWithoutClaimingStorage() {
        var families = LayoutConfig.defaults().toSettings(item -> item.path().equals("chipped_anvil")
                ? Set.of("minecraft:anvil") : Set.of(), ItemGroups.NONE).families();
        String workstations = family(families, "crafting_table");
        for (String item : List.of("furnace", "stonecutter", "chipped_anvil", "composter")) {
            assertEquals(workstations, family(families, item), item);
        }
        assertNotEquals(workstations, family(families, "barrel"));
        assertNotEquals(workstations, family(families, "mod:furnace"));
    }

    @Test
    void eachVanillaVariantTagCreatesASeparateFamily() {
        var tags = Map.of("banner", "banners", "bed", "beds", "candle", "candles",
                "dye", "dyes", "wool", "wool", "carpet", "wool_carpets");
        var families = LayoutConfig.defaults().toSettings(item -> {
            int separator = item.path().indexOf('_');
            String tag = tags.get(item.path().substring(separator + 1));
            return tag == null ? Set.of() : Set.of("minecraft:" + tag);
        }, ItemGroups.NONE).families();
        assertEquals(tags.size(), tags.keySet().stream().map(form -> {
            String white = family(families, "white_" + form);
            assertEquals(white, family(families, "red_" + form));
            return white;
        }).distinct().count());
    }

    @Test
    void explicitTagAndTableRulesHavePriorityAndAreTheOnlySavedEntries() {
        LayoutConfig config = LayoutConfig.parse("""
                {"resolvers":["tag","table","name"],"tagPrefixes":["c:player/"],"families":[
                    {"id":"my-maps","members":["#minecraft:clonable_maps"]}]}
                """).config();
        var families = config.toSettings(item -> item.path().equals("buried_treasure_map")
                ? Set.of("minecraft:clonable_maps", "c:player/exploration") : MAPS.tagsOf(item),
                ItemGroups.NONE).families();
        assertEquals("exploration", family(families, "buried_treasure_map"));
        assertEquals("my-maps", family(families, "filled_map"));
        assertNotEquals("my-maps", family(families, "map"));
        assertEquals(config.families(), LayoutConfig.parse(config.toJson()).config().families());
        assertTrue(LayoutConfig.parse(LayoutConfig.defaults().toJson()).config().families().isEmpty());
    }

    @Test
    void anExplicitTableOnlyChainDoesNotAcquireTheFallback() {
        var chain = LayoutConfig.parse("""
                {"resolvers":["table"],"families":[{"id":"manual","members":["map"]}]}
                """).config().toSettings(MAPS, ItemGroups.NONE).families();
        assertEquals("manual", family(chain, "map"));
        assertTrue(chain.resolve(ItemId.parse("filled_map")).isEmpty());
    }

    @Test
    void builtInMembershipUsesLiveTags() {
        var tags = new AtomicReference<Set<String>>(Set.of());
        var chain = LayoutConfig.defaults().toSettings(item -> tags.get(), ItemGroups.NONE)
                .families();
        assertEquals("minecraft:filled", family(chain, "filled_map"));
        tags.set(Set.of("minecraft:clonable_maps"));
        assertEquals(family(chain, "map"), family(chain, "filled_map"));
    }

    private static String family(FamilyResolverChain chain, String item) {
        return chain.resolve(ItemId.parse(item)).orElseThrow().value();
    }
}
