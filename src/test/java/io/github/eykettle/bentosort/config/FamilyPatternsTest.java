package io.github.eykettle.bentosort.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.ItemStackSpec;
import io.github.eykettle.bentosort.plan.LayoutPlanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FamilyPatternsTest {

    @Test
    void savingThroughBothFormatsKeepsSpellingAndFirstMatchPriority() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("""
                {"resolvers":["table"],"families":[
                    {"id":"first","members":["#c:ingots/*","*_banner","later:missing?"]},
                    {"id":"second","members":["minecraft:white_banner"]}]}
                """);
        assertTrue(parsed.isClean(), parsed.problems().toString());
        List<String> lines = FamilyLines.writeAll(parsed.config().families());
        List<String> problems = new ArrayList<>();
        LayoutConfig fromLines = parsed.config().withFamilies(FamilyLines.read(lines, problems));
        assertTrue(problems.isEmpty(), problems.toString());
        LayoutConfig fromFile = LayoutConfig.parse(fromLines.toJson()).config();

        assertEquals(parsed.config(), fromFile);
        assertEquals(List.of("first = #c:ingots/*, *_banner, later:missing?",
                "second = minecraft:white_banner"), lines);
        var settings = fromFile.withCompact(CompactMode.FAMILY)
                .toSettings(item -> Set.of(), ItemGroups.NONE);
        ItemId white = ItemId.parse("white_banner");
        ItemId black = ItemId.parse("black_banner");
        assertEquals(FamilyId.of("first"), settings.families().resolve(white).orElseThrow());
        var placement = assertInstanceOf(LayoutPlanner.Result.Layout.class,
                settings.plannerFor(new ContainerShape(3, 2)).arrange(List.of(
                        ItemStackSpec.of(white, 1, 16), ItemStackSpec.of(black, 1, 16)))).placement();
        assertTrue(placement.fits());
        assertEquals(1, placement.occupiedRegionCount());
        assertEquals(2, placement.contents().getFirst().fills().size());
    }

    @Test
    void aBadPatternLeavesItsNeighborsInBothFormats() {
        LayoutConfig.Parsed json = LayoutConfig.parse("""
                {"families":[{"id":"metals","members":["*:iron_ingot","c:foo[bar]","#c:ingots/*"]}]}
                """);
        List<String> problems = new ArrayList<>();
        List<LayoutConfig.FamilyEntry> lines = FamilyLines.read(
                List.of("metals = *:iron_ingot, c:foo[bar], #c:ingots/*,"), problems);

        assertEquals(json.config().families(), lines);
        assertEquals(List.of("*:iron_ingot", "#c:ingots/*"), lines.getFirst().writtenOrder());
        assertEquals(json.problems(), problems);
        assertEquals(1, problems.size());
        assertTrue(problems.getFirst().contains("c:foo[bar]"));
    }
}
