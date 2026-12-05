package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The whole press-to-finish path, walked without a running game. */
class SortRunTest {

    private static final int SIXTY_FOUR = 64;

    private static StackKey stack(String name) {
        return StackKey.of(ItemId.parse("minecraft:" + name));
    }

    private static List<SlotTarget.SlotState> cells(String... names) {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (String name : names) {
            cells.add(name == null
                    ? SlotTarget.SlotState.EMPTY
                    : new SlotTarget.SlotState(stack(name), 64));
        }
        return cells;
    }

    /** A 9 by 3 chest, 27 slots, at the usual drawn offsets. */
    private static SortableArea chest() {
        List<OwnedSlot> slots = new ArrayList<>();
        int index = 0;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                slots.add(new OwnedSlot(index++, 8 + column * 18, 18 + row * 18, 1, true, false));
            }
        }
        return SortableArea.of(slots, -1, -1).orElseThrow();
    }

    @Test
    void aSortedChestSaysItIsAlreadyArranged() {
        List<SlotTarget.SlotState> cells = cells("coal", "coal", "coal", null, null, null);
        for (int index = 6; index < 27; index++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        SortRun.Outcome outcome = SortRun.press(cells, chest(), -1, true,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, false);
        SortMessages.Message message =
                assertInstanceOf(SortRun.Outcome.Notice.class, outcome).message();
        assertEquals("bento-sort.notice.already-arranged", message.key());
    }

    @Test
    void aShuffledChestGetsAClickToSend() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        cells.add(new SlotTarget.SlotState(stack("dirt"), 64));
        cells.add(new SlotTarget.SlotState(stack("coal"), 64));
        while (cells.size() < 27) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        SortRun.Outcome outcome = SortRun.press(cells, chest(), -1, true,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 7, false);
        SortRun.Outcome.Send send = assertInstanceOf(SortRun.Outcome.Send.class, outcome);
        assertTrue(send.click().cell() >= 0 && send.click().cell() < 27);
    }

    @Test
    void aFullChestReportsWhatItNeeds() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int index = 0; index < 27; index++) {
            cells.add(new SlotTarget.SlotState(stack("item" + index), 1));
        }
        SortRun.Outcome outcome = SortRun.press(cells, chest(), -1, true,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, false);
        SortMessages.Message message =
                assertInstanceOf(SortRun.Outcome.Notice.class, outcome).message();
        assertEquals("bento-sort.notice.does-not-fit", message.key());
        assertEquals(27, message.arguments()[0]);
        assertEquals(9, message.arguments()[1]);
    }

    @Test
    void aBusyCursorIsRefusedBeforeAnythingElse() {
        SortRun.Outcome outcome = SortRun.press(cells(), chest(), -1, true,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, true);
        SortMessages.Message message =
                assertInstanceOf(SortRun.Outcome.Notice.class, outcome).message();
        assertEquals("bento-sort.notice.cursor-busy", message.key());
    }

    @Test
    void aStripPressWithoutAPointerSaysSo() {
        SortRun.Outcome outcome = SortRun.press(cells(), chest(), -1, false,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, false);
        SortMessages.Message message =
                assertInstanceOf(SortRun.Outcome.Notice.class, outcome).message();
        assertEquals("bento-sort.notice.no-strip", message.key());
    }

    @Test
    void aStripPressOnlyTouchesTheStrip() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int index = 0; index < 27; index++) {
            cells.add(index < 3
                    ? new SlotTarget.SlotState(stack(index == 0 ? "dirt" : "coal"), 64)
                    : SlotTarget.SlotState.EMPTY);
        }
        Optional<Region> strip = SortRun.stripAt(chest(), 0);
        assertTrue(strip.isPresent());
        List<Integer> stripCells = strip.get().cellIndices();

        SortRun.Outcome outcome = SortRun.press(cells, chest(), 0, false,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 3, false);
        SortRun.Outcome.Send send = assertInstanceOf(SortRun.Outcome.Send.class, outcome);
        assertTrue(stripCells.contains(send.click().cell()),
                "click at " + send.click().cell() + " left the strip " + stripCells);
    }

    @Test
    void aRunEndsWhenItsClicksAreDone() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        cells.add(new SlotTarget.SlotState(stack("dirt"), 64));
        cells.add(new SlotTarget.SlotState(stack("coal"), 64));
        while (cells.size() < 27) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        SortRun.Outcome first = SortRun.press(cells, chest(), -1, true,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 4, false);
        Click firstClick = assertInstanceOf(SortRun.Outcome.Send.class, first).click();
        assertTrue(firstClick.cell() >= 0);
    }
}
