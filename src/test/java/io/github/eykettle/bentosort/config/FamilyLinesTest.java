package io.github.eykettle.bentosort.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.ItemId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A family table is edited in a config screen, where one line is one family.
 *
 * <p>What these tests pin down is that a round trip through the lines loses nothing:
 * every family the file holds comes back with the same id, the same members and the
 * same position, and a line the player mistyped costs only that line.
 */
class FamilyLinesTest {

    @Test
    void aFamilySurvivesTheRoundTripThroughALine() {
        LayoutConfig.FamilyEntry written = LayoutConfig.FamilyEntry.of(
                FamilyId.of("iron"),
                List.of("#c:ingots/iron", "minecraft:iron_ingot", "minecraft:iron_block"));

        List<String> lines = FamilyLines.writeAll(List.of(written));
        List<String> problems = new ArrayList<>();
        List<LayoutConfig.FamilyEntry> read = FamilyLines.read(lines, problems);

        assertEquals(List.of(written), read);
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    void aLineThePlayerWroteWithItemsFirstComesBackTheWayTheyWroteIt() {
        String line = "iron = minecraft:iron_ingot, #c:ingots/iron, minecraft:iron_block";

        List<LayoutConfig.FamilyEntry> read =
                FamilyLines.read(List.of(line), new ArrayList<>());

        assertEquals(line, FamilyLines.writeAll(read).getFirst());
    }

    @Test
    void aFamilyWithNoMembersIsJustItsId() {
        LayoutConfig.FamilyEntry empty = new LayoutConfig.FamilyEntry(
                FamilyId.of("gold"), List.of(), List.of());

        assertEquals("gold", FamilyLines.write(empty));
        assertEquals(List.of(empty), FamilyLines.read(List.of("gold"), new ArrayList<>()));
    }

    @Test
    void theOrderTheLinesAreInIsTheOrderTheFamiliesSitIn() {
        List<LayoutConfig.FamilyEntry> families = FamilyLines.read(
                List.of("gold", "iron", "diamond"), new ArrayList<>());

        assertEquals(List.of("gold", "iron", "diamond"),
                families.stream().map(family -> family.id().value()).toList());
    }

    @Test
    void aBlankLineIsSkippedWithoutBeingReported() {
        List<String> problems = new ArrayList<>();

        List<LayoutConfig.FamilyEntry> families = FamilyLines.read(
                List.of("iron", "", "   ", "gold"), problems);

        assertEquals(2, families.size(), "only the named families should be read");
        assertTrue(problems.isEmpty(), "an empty line is what Add produces: " + problems);
    }

    @Test
    void aLineThatNamesNoIdIsReportedAndTheRestSurvives() {
        List<String> problems = new ArrayList<>();

        List<LayoutConfig.FamilyEntry> families = FamilyLines.read(
                List.of("iron", "= minecraft:gold_ingot", "gold"), problems);

        assertEquals(List.of("iron", "gold"),
                families.stream().map(family -> family.id().value()).toList());
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.getFirst().contains("no id"), problems.toString());
    }

    @Test
    void anEmptySlotBetweenCommasIsSpacingRatherThanAMember() {
        // In the file an empty string is an element a player wrote; in a line it is
        // what a doubled comma leaves behind, so it is dropped without comment.
        List<String> problems = new ArrayList<>();

        List<LayoutConfig.FamilyEntry> families = FamilyLines.read(
                List.of("iron = minecraft:iron_ingot, , minecraft:iron_block"), problems);

        assertEquals(List.of(ItemId.parse("minecraft:iron_ingot"),
                        ItemId.parse("minecraft:iron_block")),
                families.getFirst().itemMembers());
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    void aMemberThatCannotBeAnItemIsReportedAndLeftOut() {
        List<String> problems = new ArrayList<>();

        List<LayoutConfig.FamilyEntry> families = FamilyLines.read(
                List.of("iron = minecraft:iron_ingot, minecraft:, minecraft:iron_block"),
                problems);

        assertEquals(List.of(ItemId.parse("minecraft:iron_ingot"),
                        ItemId.parse("minecraft:iron_block")),
                families.getFirst().itemMembers());
        assertEquals(1, problems.size(), problems.toString());
    }

    @Test
    void anIdListedTwiceKeepsItsFirstLine() {
        List<String> problems = new ArrayList<>();

        List<LayoutConfig.FamilyEntry> families = FamilyLines.read(
                List.of("iron = minecraft:iron_ingot", "iron = minecraft:iron_block"), problems);

        assertEquals(1, families.size());
        assertEquals(List.of(ItemId.parse("minecraft:iron_ingot")),
                families.getFirst().itemMembers());
        assertTrue(problems.getFirst().contains("twice"), problems.toString());
    }

    @Test
    void aSpacedSeparatorAndSpacedMembersReadTheSameAsATightlyWrittenLine() {
        List<String> problems = new ArrayList<>();

        LayoutConfig.FamilyEntry spaced = FamilyLines.read(
                List.of("  iron   =   #c:ingots/iron ,  minecraft:iron_ingot  "), problems)
                .getFirst();
        LayoutConfig.FamilyEntry tight = FamilyLines.read(
                List.of("iron=#c:ingots/iron,minecraft:iron_ingot"), problems).getFirst();

        assertEquals(tight, spaced);
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    void aProblemNamesTheMemberThatCausedIt() {
        assertTrue(FamilyLines.problemWith("iron = minecraft:iron_ingot, minecraft:")
                .orElseThrow().contains("minecraft:"),
                "the message should quote the member, not just say something is wrong");
        assertTrue(FamilyLines.problemWith("iron = #").orElseThrow().contains("#"));
    }
}
