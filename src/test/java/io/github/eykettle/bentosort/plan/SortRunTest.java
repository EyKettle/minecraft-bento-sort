package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.family.ItemId;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.ContainerShape;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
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
                slots.add(new OwnedSlot(index, 8 + column * 18, 18 + row * 18, 1,
                        row * 9 + column, true));
                index++;
            }
        }
        return SortableArea.of(slots, SortableArea.containerMeant(slots, -1, -1, false), -1)
                .orElseThrow();
    }

    private static SortRun.Start press(List<SlotTarget.SlotState> cells, int hovered,
            boolean whole) {
        return SortRun.press(SortRequest.press(chest(), hovered, whole), cells,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, false, ClickPace.INSTANT,
                FrozenCells.none());
    }

    private static SortMessages.Message messageOf(SortRun.Start start) {
        return assertInstanceOf(SortRun.Start.Stopped.class, start).message();
    }

    private static Click firstClick(SortRun.Start start) {
        SortRun run = assertInstanceOf(SortRun.Start.Started.class, start).run();
        return assertInstanceOf(SortRun.Outcome.Send.class, run.step(1, true, true)).click();
    }

    private static CursorInventory finish(SortRun.Start start,
            List<SlotTarget.SlotState> cells, List<Integer> allowed) {
        SortRun run = assertInstanceOf(SortRun.Start.Started.class, start).run();
        CursorInventory walk = CursorInventory.holding(cells, item -> SIXTY_FOUR);
        boolean finished = false;
        int sent = 0;
        for (int step = 0; step < cells.size() * SIXTY_FOUR * 4; step++) {
            SortRun.Outcome outcome = run.step(1, true, true);
            if (outcome instanceof SortRun.Outcome.Send send) {
                assertTrue(allowed.contains(send.click().cell()), "click left the requested area");
                walk.apply(send.click());
                sent++;
            } else {
                assertInstanceOf(SortRun.Outcome.Finished.class, outcome);
                finished = true;
                break;
            }
        }
        assertTrue(finished, "the finite fixture did not finish");
        assertTrue(sent > 0, "a shuffled fixture must not finish without sending");
        assertEquals(0, walk.carriedCount());
        assertNull(walk.carriedItem());
        return walk;
    }

    @Test
    void aSortedChestSaysItIsAlreadyArranged() {
        List<SlotTarget.SlotState> cells = cells("coal", "coal", "coal", null, null, null);
        for (int index = 6; index < 27; index++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        assertEquals("bento-sort.notice.already-arranged", messageOf(press(cells, -1, true)).key());
    }

    @Test
    void aShuffledChestGetsAClickToSend() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        cells.add(new SlotTarget.SlotState(stack("dirt"), 64));
        cells.add(new SlotTarget.SlotState(stack("coal"), 64));
        while (cells.size() < 27) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        Click click = firstClick(press(cells, -1, true));
        assertTrue(click.cell() >= 0 && click.cell() < 27);
    }

    @Test
    void aFullChestReportsWhatItNeeds() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int index = 0; index < 27; index++) {
            cells.add(new SlotTarget.SlotState(stack("item" + index), 1));
        }
        SortMessages.Message message = messageOf(press(cells, -1, true));
        assertEquals("bento-sort.notice.does-not-fit", message.key());
        assertEquals(27, message.arguments()[0]);
        assertEquals(9, message.arguments()[1]);
    }

    @Test
    void aBusyCursorIsRefusedBeforeAnythingElse() {
        SortRun.Start start = SortRun.press(SortRequest.press(chest(), -1, true), cells(),
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, true, ClickPace.INSTANT,
                FrozenCells.none());
        assertEquals("bento-sort.notice.cursor-busy", messageOf(start).key());
    }

    @Test
    void aStripPressWhoseCellsAreAllProtectedIsRefused() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int index = 0; index < 27; index++) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        cells.set(0, new SlotTarget.SlotState(stack("bundle"), 1));
        cells.set(1, new SlotTarget.SlotState(stack("bundle"), 1));
        cells.set(2, new SlotTarget.SlotState(stack("bundle"), 1));
        Optional<Region> strip = SortRun.stripAt(chest(), 0, LayoutSettings.defaults());
        assertTrue(strip.isPresent());
        FrozenCells frozen = FrozenCells.at(strip.get().cellIndices());

        SortRun.Start start = SortRun.press(SortRequest.press(chest(), 0, false), cells,
                LayoutSettings.defaults(), item -> SIXTY_FOUR, 1, false, ClickPace.INSTANT,
                frozen);

        assertEquals("bento-sort.notice.blocked-by-container", messageOf(start).key());
        assertEquals(3, messageOf(start).arguments()[0]);
    }

    @Test
    void aStripPressWithoutAPointerSaysSo() {
        assertEquals("bento-sort.notice.no-strip", messageOf(press(cells(), -1, false)).key());
    }

    @Test
    void aStripPressOnlyTouchesTheStrip() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int index = 0; index < 27; index++) {
            cells.add(index < 3
                    ? new SlotTarget.SlotState(stack(index == 0 ? "dirt" : "coal"), 64)
                    : new SlotTarget.SlotState(stack("stone"), 7));
        }
        List<SlotTarget.SlotState> before = List.copyOf(cells);
        CursorInventory walk = finish(press(cells, 0, false), cells, List.of(0, 1, 2));
        assertEquals(cells("coal", "coal", "dirt"), walk.cells().subList(0, 3));
        assertEquals(before.subList(3, 27), walk.cells().subList(3, 27));
        assertEquals(before, cells);
    }

    @Test
    void aRunEndsWhenItsClicksAreDone() {
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        cells.add(new SlotTarget.SlotState(stack("dirt"), 64));
        cells.add(new SlotTarget.SlotState(stack("coal"), 64));
        while (cells.size() < 27) {
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        List<SlotTarget.SlotState> before = List.copyOf(cells);
        CursorInventory walk = finish(press(cells, -1, true), cells,
                IntStream.range(0, 27).boxed().toList());
        List<SlotTarget.SlotState> expected = new ArrayList<>();
        for (int index = 0; index < 27; index++) {
            expected.add(SlotTarget.SlotState.EMPTY);
        }
        expected.set(0, new SlotTarget.SlotState(stack("coal"), 64));
        expected.set(9, new SlotTarget.SlotState(stack("dirt"), 64));
        assertEquals(expected, walk.cells());
        assertEquals(before, cells);
    }
}
