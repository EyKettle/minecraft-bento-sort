package io.github.eykettle.bentosort.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.ClickPacer;
import io.github.eykettle.bentosort.click.CursorInventory;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SortPacingTest {

    private record Replay(SortRun run, CursorInventory inventory, ClickPacer pacer) {
        int drain() {
            int sent = 0;
            for (int limit = 0; limit < 30; limit++) {
                SortRun.Outcome outcome = run.step(7, true, pacer.canSend(run.pace()));
                if (outcome instanceof SortRun.Outcome.Send send) {
                    pacer.sent(run.pace());
                    inventory.apply(send.click());
                    sent++;
                } else {
                    assertTrue(outcome instanceof SortRun.Outcome.Idle
                            || outcome instanceof SortRun.Outcome.Finished);
                    return sent;
                }
            }
            throw new AssertionError("the run did not stop dispatching");
        }
    }

    private static Replay replay(ClickPace pace, ClickPacer pacer) {
        List<OwnedSlot> slots = new ArrayList<>();
        List<SlotTarget.SlotState> cells = new ArrayList<>();
        for (int cell = 0; cell < 27; cell++) {
            slots.add(new OwnedSlot(cell, cell % 9 * 18, cell / 9 * 18, 1, cell, true));
            cells.add(SlotTarget.SlotState.EMPTY);
        }
        cells.set(0, new SlotTarget.SlotState(StackKey.parse("minecraft:dirt"), 64));
        cells.set(1, new SlotTarget.SlotState(StackKey.parse("minecraft:coal"), 64));
        SortableArea area = SortableArea.of(slots, 1, -1).orElseThrow();
        SortRun.Start start = SortRun.press(SortRequest.press(area, -1, true), cells,
                LayoutSettings.defaults(), ignored -> 64, 7, false, pace, FrozenCells.none());
        return new Replay(assertInstanceOf(SortRun.Start.Started.class, start).run(),
                CursorInventory.holding(cells, ignored -> 64), pacer);
    }

    private static void assertTarget(Replay replay) {
        assertEquals(new SlotTarget.SlotState(StackKey.parse("minecraft:coal"), 64),
                replay.inventory().at(0));
        assertEquals(new SlotTarget.SlotState(StackKey.parse("minecraft:dirt"), 64),
                replay.inventory().at(9));
        assertEquals(2, replay.inventory().cells().stream()
                .filter(SlotTarget.SlotState::isOccupied).count());
        assertEquals(0, replay.inventory().carriedCount());
        assertInstanceOf(SortRun.Outcome.Finished.class, replay.run().step(7, true, false));
    }

    @Test
    void synchronousPredictionDoesNotEarnAnotherPacedClick() {
        Replay replay = replay(ClickPace.PACED, new ClickPacer());
        assertEquals(1, replay.drain());
        assertEquals(64, replay.inventory().carriedCount());
        assertEquals(0, replay.drain());
        assertEquals(0, replay.drain());
    }

    @Test
    void eachNewTickEarnsOneClickUntilTheTargetIsReached() {
        Replay replay = replay(ClickPace.PACED, new ClickPacer());
        for (int tick = 0; tick < 4; tick++) {
            replay.pacer().beginTick();
            assertEquals(1, replay.drain());
            assertEquals(0, replay.drain());
        }
        assertTarget(replay);
    }

    @Test
    void instantDispatchReachesTheSameTargetWithoutANewTick() {
        Replay replay = replay(ClickPace.INSTANT, new ClickPacer());
        assertEquals(4, replay.drain());
        assertTarget(replay);
    }

    @Test
    void aNewRunCannotBypassTheSpentTickLimit() {
        ClickPacer pacer = new ClickPacer();
        assertEquals(1, replay(ClickPace.PACED, pacer).drain());
        Replay another = replay(ClickPace.PACED, pacer);
        assertEquals(0, another.drain());
        pacer.beginTick();
        assertEquals(1, another.drain());
    }

    @Test
    void closeAndMenuReplacementCancelEvenWhenTheTickLimitIsSpent() {
        Replay replay = replay(ClickPace.PACED, new ClickPacer());
        assertEquals(1, replay.drain());
        assertEquals("bento-sort.notice.cancelled", assertInstanceOf(SortRun.Outcome.Notice.class,
                replay.run().step(8, true, false)).message().key());
        assertEquals("bento-sort.notice.cancelled", assertInstanceOf(SortRun.Outcome.Notice.class,
                replay.run().step(7, false, false)).message().key());
        assertEquals(64, replay.inventory().carriedCount());
    }
}
