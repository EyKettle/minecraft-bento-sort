package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.family.FamilyId;
import io.github.eykettle.bentosort.family.FamilyMembership;
import io.github.eykettle.bentosort.family.FamilyResolverChain;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.slots.MenuKind;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import io.github.eykettle.bentosort.deposit.DepositMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * What a screen is sorted as, and what it is refused as.
 *
 * <p>The two questions a player can tell apart by looking are "is this storage" and
 * "do I know this screen", and the difference shows up here as which refusal comes
 * back. A screen refused for the wrong reason is a screen whose message is a lie.
 */
class SortRequestTest {

    private static final int CHEST = 1;
    private static final int PLAYER = 2;

    private static final int SIXTY_FOUR = 64;

    /** A chest of 9 by 3 with the player's nine by four below it. */
    private static OpenedMenu chest(MenuKind kind) {
        List<OwnedSlot> slots = new ArrayList<>();
        int index = 0;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index,
                        8 + column * 18, 18 + row * 18, CHEST, row * 9 + column, true));
                index++;
            }
        }
        addPlayer(slots, index);
        return new OpenedMenu(kind, slots, PLAYER);
    }

    /** The player's inventory alone, as the inventory screen presents it. */
    private static OpenedMenu inventoryOnly() {
        List<OwnedSlot> slots = new ArrayList<>();
        addPlayer(slots, 0);
        return new OpenedMenu(MenuKind.OWN_INVENTORY, slots, PLAYER);
    }

    private static void addPlayer(List<OwnedSlot> slots,
            int start) {
        int index = start;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index,
                        8 + column * 18, 84 + row * 18, PLAYER, 9 + row * 9 + column, true));
                index++;
            }
        }
        for (int column = 0; column < 9; column++) {
            slots.add(new OwnedSlot(index,
                    8 + column * 18, 142, PLAYER, column, true));
            index++;
        }
    }

    @Test
    void aChestIsAnArea() {
        SortRequest.Aim aim = SortRequest.aim(chest(MenuKind.STORAGE), -1, true);
        assertInstanceOf(SortRequest.Aim.Area.class, aim);
    }

    @Test
    void aCraftingScreenTargetsThePlayersInventoryAndNeverExternalStorage() {
        OpenedMenu menu = chest(MenuKind.CRAFTING);
        SortRequest.Aim.Area chosen = assertInstanceOf(SortRequest.Aim.Area.class,
                SortRequest.aim(menu, 0, true));

        assertEquals(27, chosen.area().slots().size());
        assertTrue(chosen.area().slots().stream()
                .allMatch(slot -> slot.containerId() == PLAYER));
        assertTrue(SortableArea.externalStorage(menu, true).isEmpty());
        int hoveredCell = chosen.area().grid().cellIndexOf(0);
        assertEquals(-1, hoveredCell, "a work slot is outside the selected player grid");
        SortRun.Start strip = SortRun.press(SortRequest.press(chosen.area(), hoveredCell, false),
                Collections.nCopies(27, SlotTarget.SlotState.EMPTY),
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, false,
                ClickPace.INSTANT, FrozenCells.none());
        assertEquals("bento-sort.notice.no-strip",
                assertInstanceOf(SortRun.Start.Stopped.class, strip).message().key());
    }

    @Test
    void aCraftingScreenWithoutPlayerSlotsHasNoGrid() {
        OpenedMenu menu = new OpenedMenu(MenuKind.CRAFTING,
                List.of(new OwnedSlot(0, 8, 18, CHEST, 0, true)), -1);

        assertInstanceOf(SortRequest.Aim.NoGrid.class, SortRequest.aim(menu, -1, true));
    }

    @Test
    void anUnknownScreenIsRefusedOnlyWhenThePlayerTurnedItOff() {
        assertInstanceOf(SortRequest.Aim.Unknown.class,
                SortRequest.aim(chest(MenuKind.UNKNOWN), -1, false));
        assertInstanceOf(SortRequest.Aim.Area.class,
                SortRequest.aim(chest(MenuKind.UNKNOWN), -1, true));
    }

    @Test
    void aSortThatStartsOnItsOwnCarriesNoPointer() {
        SortableArea area = SortRequest.areaOf(
                SortRequest.aim(chest(MenuKind.STORAGE), -1, true)).orElseThrow();

        // A key press is answered from the pointer, so the request has to carry it. The
        // two sorts the player did not press for have no pointer to carry, and a request
        // that named one would let a later step read the pointer a second time and reach a
        // different container than the one this sort had already settled on.
        assertEquals(-1, SortRequest.onOpen(area).hoveredCell());
        assertTrue(SortRequest.onOpen(area).wholeContainer());
        assertEquals(-1, SortRequest.afterTransfer(area).hoveredCell());
        assertTrue(SortRequest.afterTransfer(area).wholeContainer());
    }

    @Test
    void thePlayersOwnInventoryScreenSortsItsMainGrid() {
        SortRequest.Aim aim = SortRequest.aim(inventoryOnly(), -1, true);
        SortRequest.Aim.Area chosen = assertInstanceOf(SortRequest.Aim.Area.class, aim);
        assertEquals(27, chosen.area().slots().size(), "the main grid, not the hotbar");
    }

    @Test
    void storageWhoseSlotsDoNotFormARectangleIsRefusedAsNoGrid() {
        List<OwnedSlot> slots = List.of(
                new OwnedSlot(0, 8, 18, CHEST, 0, true),
                new OwnedSlot(1, 26, 18, CHEST, 1, true),
                new OwnedSlot(2, 17, 36, CHEST, 2, true));
        SortRequest.Aim aim = SortRequest.aim(new OpenedMenu(MenuKind.STORAGE, slots, -1), -1, true);
        assertInstanceOf(SortRequest.Aim.NoGrid.class, aim);
    }

    @Test
    void aPressIsAnsweredAndAnOpenIsNot() {
        SortRequest pressed = SortRequest.press(
                SortRequest.areaOf(SortRequest.aim(chest(MenuKind.STORAGE), -1, true)).orElseThrow(),
                -1, true);
        assertTrue(pressed.announce());
        SortRequest opened = SortRequest.onOpen(pressed.area());
        assertFalse(opened.announce());
        SortRequest transferred = SortRequest.afterTransfer(pressed.area());
        assertFalse(transferred.announce());
        assertNotSame(opened.trigger(), transferred.trigger(),
                "opening a container and receiving a stack are different reasons");
    }

    /** A category page lookup that answers from a table, for the folding tests below. */
    private static ItemGroups pages(java.util.Map<String, String> pageOfItem) {
        return item -> {
            String page = pageOfItem.get(item.path());
            return page == null ? Set.of() : Set.of(page);
        };
    }

    private static LayoutSettings settingsWith(ItemGroups groups) {
        List<FamilyMembership> table = List.of(
                new FamilyMembership(ItemId.parse("minecraft:grass_block"), FamilyId.of("grass")),
                new FamilyMembership(ItemId.parse("minecraft:dirt"), FamilyId.of("dirt")));
        return new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(), table),
                FamilyOrder.empty(),
                item -> Set.of(),
                List.of(),
                RegionWidthPolicy.GREEDY,
                CompactMode.AUTO,
                groups,
                false,
                DepositMode.OFF,
                true);
    }

    private static List<StackKey> groupKeys(LayoutSettings settings, String... items) {
        List<ItemStackSpec> contents = new ArrayList<>();
        for (String item : items) {
            contents.add(ItemStackSpec.of(ItemId.parse(item), SIXTY_FOUR, SIXTY_FOUR));
        }
        List<StackGroup> groups = settings.plannerFor(new ContainerShape(9, 3))
                .group(contents, CompressionLevel.TAG_GROUP).orElseThrow();
        List<StackKey> keys = new ArrayList<>();
        for (StackGroup group : groups) {
            keys.add(group.items().getFirst().stack());
        }
        return keys;
    }

    @Test
    void theGamesCategoryPageFoldsTwoItemsNoFamilyNamesTogether() {
        LayoutSettings settings = settingsWith(
                pages(java.util.Map.of("grass_block", "building_blocks", "dirt", "building_blocks")));
        List<StackGroup> groups = settings.plannerFor(new ContainerShape(9, 3)).group(
                List.of(ItemStackSpec.of(ItemId.parse("minecraft:grass_block"), 64, 64),
                        ItemStackSpec.of(ItemId.parse("minecraft:dirt"), 64, 64)),
                CompressionLevel.TAG_GROUP).orElseThrow();
        assertEquals(1, groups.size(), "one page, one group");
        assertEquals(2, groups.getFirst().itemTypeCount());
    }

    @Test
    void aCategoryPageOutranksTheFamilyName() {
        LayoutSettings settings =
                settingsWith(pages(java.util.Map.of("grass_block", "natural", "dirt", "natural")));
        List<StackGroup> groups = settings.plannerFor(new ContainerShape(9, 3)).group(
                List.of(ItemStackSpec.of(ItemId.parse("minecraft:grass_block"), 64, 64),
                        ItemStackSpec.of(ItemId.parse("minecraft:dirt"), 64, 64)),
                CompressionLevel.TAG_GROUP).orElseThrow();
        assertEquals(1, groups.size());
    }

    @Test
    void anItemOnNoPageFallsBackToItsFamily() {
        LayoutSettings settings = settingsWith(pages(java.util.Map.of()));
        List<StackGroup> groups = settings.plannerFor(new ContainerShape(9, 3)).group(
                List.of(ItemStackSpec.of(ItemId.parse("minecraft:grass_block"), 64, 64),
                        ItemStackSpec.of(ItemId.parse("minecraft:dirt"), 64, 64)),
                CompressionLevel.TAG_GROUP).orElseThrow();
        assertEquals(2, groups.size(), "two families, two groups");
    }

    @Test
    void aConfiguredTagPrefixStillOutranksThePage() {
        LayoutSettings settings = new LayoutSettings(
                FamilyResolverChain.defaultOrder(item -> Set.of(), List.of(),
                        List.of(new FamilyMembership(ItemId.parse("minecraft:dirt"),
                                FamilyId.of("dirt")))),
                FamilyOrder.empty(),
                item -> item.path().equals("dirt") ? Set.of("c:soil") : Set.of(),
                List.of("c:"),
                RegionWidthPolicy.GREEDY,
                CompactMode.AUTO,
                pages(java.util.Map.of("grass_block", "building_blocks", "dirt", "building_blocks")),
                false,
                DepositMode.OFF,
                true);
        List<StackGroup> groups = settings.plannerFor(new ContainerShape(9, 3)).group(
                List.of(ItemStackSpec.of(ItemId.parse("minecraft:grass_block"), 64, 64),
                        ItemStackSpec.of(ItemId.parse("minecraft:dirt"), 64, 64)),
                CompressionLevel.TAG_GROUP).orElseThrow();
        assertEquals(2, groups.size(), "the tag names one item, the page is not reached for it");
    }

    @Test
    void aPageOnlyFoldsAtTheTightestLevel() {
        LayoutSettings settings =
                settingsWith(pages(java.util.Map.of("grass_block", "natural", "dirt", "natural")));
        LayoutPlanner planner = settings.plannerFor(new ContainerShape(9, 3));
        List<ItemStackSpec> contents = List.of(
                ItemStackSpec.of(ItemId.parse("minecraft:grass_block"), 64, 64),
                ItemStackSpec.of(ItemId.parse("minecraft:dirt"), 64, 64));
        assertEquals(2, planner.group(contents, CompressionLevel.SEPARATE).orElseThrow().size());
        assertEquals(2, planner.group(contents, CompressionLevel.FAMILY).orElseThrow().size());
        assertEquals(1, planner.group(contents, CompressionLevel.TAG_GROUP).orElseThrow().size());
    }
}
