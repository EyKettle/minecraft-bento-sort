package io.github.eykettle.bentosort.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMember;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.TagIndex;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import io.github.eykettle.bentosort.plan.ItemGroups;
import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.deposit.DepositMode;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * A configuration file is hand-written, so a typo is ordinary.
 *
 * <p>The rule these tests pin down is that one bad field never costs the player
 * the rest of their arrangement: the file is read as far as it can be, the parts
 * that could not be read are reported, and those parts fall back to the documented
 * default rather than to an arbitrary guess.
 */
class LayoutConfigTest {

    private static final TagIndex NO_TAGS = item -> Set.of();

    @Test
    void anEmptyFileIsTheDocumentedDefault() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{}");

        assertTrue(parsed.isClean());
        assertEquals(RegionWidthPolicy.GREEDY, parsed.config().widthPolicy());
        assertTrue(parsed.config().resolveByName());
        assertFalse(parsed.config().resolveByTag());
        assertFalse(parsed.config().resolveByTable());
    }

    @Test
    void theWidthPolicyIsRead() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"widthPolicy\": \"even\"}");

        assertTrue(parsed.isClean());
        assertEquals(RegionWidthPolicy.EVEN, parsed.config().widthPolicy());
    }

    @Test
    void anUnknownWidthPolicyKeepsTheDefaultAndSaysSo() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"widthPolicy\": \"diagonal\"}");

        assertFalse(parsed.isClean());
        assertEquals(RegionWidthPolicy.GREEDY, parsed.config().widthPolicy());
        assertTrue(parsed.problems().getFirst().contains("diagonal"),
                "the report should quote what was written: " + parsed.problems());
    }

    @Test
    void familiesKeepTheOrderTheyAreWrittenIn() {
        String json = """
                {
                  "families": [
                    {"id": "gold", "members": ["minecraft:gold_ingot"]},
                    {"id": "iron", "members": ["minecraft:iron_ingot"]}
                  ]
                }
                """;

        LayoutConfig config = LayoutConfig.parse(json).config();

        assertEquals(2, config.families().size());
        assertEquals("gold", config.families().get(0).id().value());
        assertEquals("iron", config.families().get(1).id().value());
        assertEquals(List.of("gold", "iron"),
                config.order().families().stream().map(id -> id.value()).toList());
    }

    @Test
    void aMemberWrittenWithAHashIsATag() {
        String json = """
                {"families": [{"id": "metal", "members": ["#c:ingots", "minecraft:redstone"]}]}
                """;

        LayoutConfig config = LayoutConfig.parse(json).config();

        assertEquals(List.of("#c:ingots", "minecraft:redstone"),
                config.families().getFirst().writtenOrder());
        assertEquals(FamilyId.of("metal"), config.familyTable(item -> Set.of("c:ingots"))
                .resolve(ItemId.parse("gold_ingot")).orElseThrow());
        assertTrue(config.familyTable(NO_TAGS).resolve(ItemId.parse("c:ingots")).isEmpty());
    }

    @Test
    void anItemWrittenWithoutANamespaceDefaultsToMinecraft() {
        String json = """
                {"families": [{"id": "metal", "members": ["iron_ingot"]}]}
                """;

        LayoutConfig config = LayoutConfig.parse(json).config();
        var table = config.familyTable(NO_TAGS);

        assertEquals(List.of("iron_ingot"), config.families().getFirst().writtenOrder());
        assertEquals(FamilyId.of("metal"), table.resolve(ItemId.parse("minecraft:iron_ingot"))
                .orElseThrow());
        assertTrue(table.resolve(ItemId.parse("other:iron_ingot")).isEmpty());
    }

    @Test
    void aDuplicateFamilyIsReportedAndTheFirstIsKept() {
        String json = """
                {"families": [
                  {"id": "gold", "members": ["minecraft:gold_ingot"]},
                  {"id": "gold", "members": ["minecraft:gold_block"]}
                ]}
                """;

        LayoutConfig.Parsed parsed = LayoutConfig.parse(json);

        assertEquals(1, parsed.config().families().size());
        assertTrue(parsed.problems().stream().anyMatch(p -> p.contains("twice")),
                "the report should say the family was listed twice: " + parsed.problems());
        assertEquals(List.of("minecraft:gold_ingot"),
                parsed.config().families().getFirst().writtenOrder());
    }

    @Test
    void aFamilyWithoutAnIdIsSkippedAndTheRestSurvives() {
        String json = """
                {"families": [
                  {"members": ["minecraft:gold_ingot"]},
                  {"id": "iron", "members": ["minecraft:iron_ingot"]}
                ]}
                """;

        LayoutConfig.Parsed parsed = LayoutConfig.parse(json);

        assertEquals(1, parsed.config().families().size());
        assertEquals("iron", parsed.config().families().getFirst().id().value());
        assertFalse(parsed.isClean());
    }

    @Test
    void brokenJsonFallsBackToDefaultsInsteadOfThrowing() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"families\": [");

        assertFalse(parsed.isClean());
        assertEquals(LayoutConfig.defaults().widthPolicy(), parsed.config().widthPolicy());
        assertTrue(parsed.config().families().isEmpty());
    }

    @Test
    void aFileThatIsNotAnObjectIsReported() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("[1, 2, 3]");

        assertFalse(parsed.isClean());
        assertTrue(parsed.problems().getFirst().contains("not a JSON object"));
    }

    @Test
    void tagResolutionWithoutAPrefixIsSwitchedOffRatherThanLeftBroken() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse(
                "{\"resolvers\": [\"tag\", \"name\"], \"tagPrefixes\": []}");

        assertFalse(parsed.config().resolveByTag(),
                "a tag resolver with no prefix can claim nothing, so it must not be built");
        assertTrue(parsed.config().resolveByName());
        assertFalse(parsed.isClean());
    }

    @Test
    void theResolversAreReadInTheOrderTheyAreWritten() {
        LayoutConfig config = LayoutConfig.parse(
                "{\"resolvers\": [\"name\", \"tag\"], \"tagPrefixes\": [\"c:\"]}").config();

        assertTrue(config.resolveByName());
        assertTrue(config.resolveByTag());
        assertFalse(config.resolveByTable());
    }

    @Test
    void anUnknownResolverIsReportedAndTheKnownOnesStillWork() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse(
                "{\"resolvers\": [\"wizardry\", \"name\"]}");

        assertTrue(parsed.config().resolveByName());
        assertFalse(parsed.isClean());
        assertTrue(parsed.problems().stream().anyMatch(p -> p.contains("wizardry")));
    }

    @Test
    void aFileWithNoResolverAtAllFallsBackToTheNameResolver() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"resolvers\": []}");

        assertTrue(parsed.config().resolveByName(),
                "with nothing switched on no item could be named at all");
        assertFalse(parsed.isClean());
    }

    @Test
    void theSettingsCarryThePolicyAndTheTagPrefixes() {
        LayoutConfig config = LayoutConfig.parse("""
                {"widthPolicy": "even", "resolvers": ["tag", "name"], "tagPrefixes": ["c:"]}
                """).config();

        LayoutSettings settings = config.toSettings(NO_TAGS, ItemGroups.NONE);

        assertEquals(RegionWidthPolicy.EVEN, settings.widthPolicy());
        assertEquals(List.of("c:"), settings.groupTagPrefixes());
        assertEquals(List.of("tag", "built-in", "name"), settings.families().resolverKinds());
    }

    @Test
    void aTableFamilyNamesItsMembersWhenTheChainAsksIt() {
        LayoutConfig config = LayoutConfig.parse("""
                {"resolvers": ["table", "name"],
                 "families": [{"id": "metal", "members": ["minecraft:redstone"]}]}
                """).config();

        LayoutSettings settings = config.toSettings(NO_TAGS, ItemGroups.NONE);

        assertEquals("metal",
                settings.families().resolve(ItemId.parse("minecraft:redstone")).orElseThrow()
                        .value());
    }

    @Test
    void theFirstTableFamilyTracksLiveTagsBeforeLaterExactMembers() {
        LayoutConfig config = LayoutConfig.parse("""
                {"resolvers": ["table", "name"], "families": [
                   {"id": "first", "members": ["#c:ingots"]},
                   {"id": "second", "members": ["iron_ingot"]}]}
                """).config();
        AtomicReference<Set<String>> live = new AtomicReference<>(Set.of("c:ingots"));
        var families = config.toSettings(item -> live.get(), ItemGroups.NONE).families();
        ItemId iron = ItemId.parse("iron_ingot");

        assertEquals(FamilyId.of("first"), families.resolve(iron).orElseThrow());
        live.set(Set.of());
        assertEquals(FamilyId.of("second"), families.resolve(iron).orElseThrow());
    }

    @Test
    void aTagFamilyIsNamedByTheTagItCarries() {
        TagIndex tags = item -> item.path().equals("iron_ingot")
                ? Set.of("c:ingots/iron")
                : Set.of();
        LayoutConfig config = LayoutConfig.parse("""
                {"resolvers": ["tag", "name"], "tagPrefixes": ["c:ingots/"]}
                """).config();

        LayoutSettings settings = config.toSettings(tags, ItemGroups.NONE);

        assertEquals("iron",
                settings.families().resolve(ItemId.parse("minecraft:iron_ingot")).orElseThrow()
                        .value());
    }

    @Test
    void anItemNoTableNamesFallsThroughToItsRegistryName() {
        LayoutConfig config = LayoutConfig.parse("""
                {"resolvers": ["table", "name"],
                 "families": [{"id": "metal", "members": ["minecraft:redstone"]}]}
                """).config();

        LayoutSettings settings = config.toSettings(NO_TAGS, ItemGroups.NONE);

        // The name resolver names a family after the item's whole registry name, so
        // the namespace is part of the family and two mods' "iron_ingot" stay apart.
        assertEquals("minecraft:iron",
                settings.families().resolve(ItemId.parse("minecraft:iron_ingot")).orElseThrow()
                        .value());
    }

    @Test
    void whatIsWrittenCanBeReadBack() {
        LayoutConfig original = new LayoutConfig(
                RegionWidthPolicy.EVEN,
                ClickPace.PACED,
                CompactMode.ALL,
                true,
                DepositMode.ALWAYS,
                true,
                true,
                true,
                true,
                true,
                List.of("c:", "forge:"),
                List.of(new LayoutConfig.FamilyEntry(FamilyId.of("metal"),
                        List.of(FamilyMember.parse("#c:ingots"), FamilyMember.parse("redstone")))));

        LayoutConfig.Parsed parsed = LayoutConfig.parse(original.toJson());

        assertTrue(parsed.isClean(), "a file written by this mod must read back clean: "
                + parsed.problems());
        assertEquals(original, parsed.config());
    }

    @Test
    void theCompactModeIsRead() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"compact\": \"family\"}");

        assertTrue(parsed.isClean());
        assertEquals(CompactMode.FAMILY, parsed.config().compact());
    }

    @Test
    void sortingOnOpenIsOffUnlessTheFileSaysOtherwise() {
        assertFalse(LayoutConfig.defaults().sortOnOpen(),
                "a fresh install does not rearrange anything the player did not ask for");
    }

    @Test
    void sortingOnOpenIsRead() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"sortOnOpen\": true}");

        assertTrue(parsed.isClean(), parsed.problems().toString());
        assertTrue(parsed.config().sortOnOpen());
    }

    @Test
    void depositModeIsOffUnlessTheFileSaysOtherwise() {
        assertEquals(DepositMode.OFF, LayoutConfig.defaults().depositMode(),
                "a fresh install leaves a shift-click exactly where the game puts it");
    }

    @Test
    void depositModeIsRead() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"depositMode\": \"ALWAYS\"}");

        assertTrue(parsed.isClean(), parsed.problems().toString());
        assertEquals(DepositMode.ALWAYS, parsed.config().depositMode());
    }

    @Test
    void depositModeReachesTheSettings() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"depositMode\": \"ALWAYS\"}");

        assertEquals(DepositMode.ALWAYS,
                parsed.config().toSettings(item -> Set.of(), ItemGroups.NONE).depositMode(),
                "the screen that intercepts a shift-click reads this one value");
    }

    @Test
    void aDepositModeThatIsNotANameKeepsTheDefaultAndSaysSo() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"depositMode\": true}");

        assertEquals(DepositMode.OFF, parsed.config().depositMode());
        assertFalse(parsed.isClean());
    }

    @Test
    void anUnknownDepositModeKeepsTheDefaultAndSaysSo() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"depositMode\": \"SOMETIMES\"}");

        assertEquals(DepositMode.OFF, parsed.config().depositMode());
        assertFalse(parsed.isClean());
        assertTrue(parsed.problems().get(0).contains("SOMETIMES"), parsed.problems().toString());
    }

    @Test
    void changingOneSettingLeavesTheOthersAlone() {
        LayoutConfig before = LayoutConfig.parse(
                "{\"depositMode\": \"ALWAYS\", \"sortOnOpen\": true, \"pace\": \"PACED\"}")
                .config();

        LayoutConfig after = before.withCompact(CompactMode.ALL);

        assertEquals(DepositMode.ALWAYS, after.depositMode(),
                "a command for one setting must not reset another");
        assertTrue(after.sortOnOpen());
        assertEquals(ClickPace.PACED, after.pace());
    }

    @Test
    void aSortOnOpenThatIsNotABooleanKeepsTheDefaultAndSaysSo() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"sortOnOpen\": \"yes\"}");

        assertFalse(parsed.config().sortOnOpen());
        assertEquals(1, parsed.problems().size(), parsed.problems().toString());
    }

    @Test
    void aCompactModeThatIsNotANameKeepsTheDefaultAndSaysSo() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"compact\": 3}");

        assertFalse(parsed.isClean());
        assertEquals(CompactMode.AUTO, parsed.config().compact());
    }

    @Test
    void anUnknownCompactModeKeepsTheDefaultAndSaysSo() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("{\"compact\": \"dense\"}");

        assertFalse(parsed.isClean());
        assertEquals(CompactMode.AUTO, parsed.config().compact());
    }

    @Test
    void theCompactModeReachesTheSettings() {
        LayoutSettings settings = LayoutConfig.parse("{\"compact\": \"all\"}")
                .config().toSettings(NO_TAGS, ItemGroups.NONE);

        assertEquals(CompactMode.ALL, settings.compact());
    }

    @Test
    void aMembershipLookupAnswersForTheItemsTheFileNames() {
        LayoutConfig config = LayoutConfig.parse("""
                {"families": [{"id": "metal", "members": ["minecraft:redstone"]}]}
                """).config();

        var table = config.familyTable(NO_TAGS);
        assertEquals(FamilyId.of("metal"), table.resolve(ItemId.parse("redstone")).orElseThrow());
        assertTrue(table.resolve(ItemId.parse("iron_ingot")).isEmpty());
    }

    @Test
    void aTagMemberIsRememberedAsATag() {
        LayoutConfig config = new LayoutConfig(
                RegionWidthPolicy.GREEDY, ClickPace.INSTANT, CompactMode.AUTO, false,
                DepositMode.OFF, true, true, false, false, true,
                List.of("c:"),
                List.of(new LayoutConfig.FamilyEntry(FamilyId.of("metals"),
                        List.of(FamilyMember.parse("#c:ingots")))));

        assertEquals(List.of("#c:ingots"), config.families().getFirst().writtenOrder());
    }

    @Test
    void aMemberThatNamesNothingIsReportedRatherThanThrown() {
        // Each of these would be a crash if the reader passed it straight to ItemId,
        // and an empty string is what a trailing comma in the file leaves behind.
        for (String bad : List.of("", "   ", "#", "minecraft:", ":iron_ingot")) {
            LayoutConfig.Parsed parsed = LayoutConfig.parse(
                    "{\"families\": [{\"id\": \"a\", \"members\": [\"" + bad + "\"]}]}");

            assertTrue(parsed.config().families().getFirst().members().isEmpty(),
                    "a bad member should not be kept: " + bad);
            assertTrue(parsed.problems().stream().anyMatch(p -> p.contains("names nothing")),
                    "the reader should say what it skipped: " + parsed.problems());
        }
    }

    @Test
    void aMemberListedTwiceIsKeptOnceAndReported() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse(
                "{\"families\": [{\"id\": \"a\", \"members\": [\"#c:ingots\", \"#c:ingots\"]}]}");

        assertEquals(List.of("#c:ingots"), parsed.config().families().getFirst().writtenOrder());
        assertTrue(parsed.problems().stream().anyMatch(p -> p.contains("twice")),
                "a repeated member should be reported: " + parsed.problems());
    }

    @Test
    void aBlankTagPrefixIsDroppedBecauseItWouldMatchEveryTag() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse(
                "{\"resolvers\": [\"tag\"], \"tagPrefixes\": [\"\", \"c:ingots/\"]}");

        assertEquals(List.of("c:ingots/"), parsed.config().tagPrefixes());
        assertTrue(parsed.config().resolveByTag(),
                "a usable prefix is still there, so tag resolution stays on");
        assertTrue(parsed.problems().stream().anyMatch(p -> p.contains("blank")),
                "the dropped prefix should be reported: " + parsed.problems());
    }

    @Test
    void oneBadMemberDoesNotCostTheRestOfTheFamily() {
        LayoutConfig.Parsed parsed = LayoutConfig.parse("""
                {"families": [{"id": "metal",
                  "members": ["minecraft:iron_ingot", "", "minecraft:gold_ingot"]}]}
                """);

        assertEquals(List.of("minecraft:iron_ingot", "minecraft:gold_ingot"),
                parsed.config().families().getFirst().writtenOrder());
        assertEquals(1, parsed.problems().size(), parsed.problems().toString());
    }
}
