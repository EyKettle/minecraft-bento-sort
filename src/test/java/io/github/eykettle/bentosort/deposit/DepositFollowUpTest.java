package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.slots.OwnedSlot;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DepositFollowUpTest {

    private static final SortableArea AREA = SortableArea.of(
            List.of(new OwnedSlot(0, 8, 18, 0, 0, true)), 0, 1).orElseThrow();

    private final Object screen = new Object();
    private final DepositFollowUp<Object> deposits = new DepositFollowUp<>();

    @Test
    void aSingleClickIsReadyAfterRelease() {
        deposits.schedule(screen, AREA);

        assertEquals(Optional.of(AREA), deposits.takeReady(screen, false, false));
    }

    @Test
    void aDragThroughThreeSlotsSortsOnceAfterRelease() {
        for (int crossed = 0; crossed < 3; crossed++) {
            deposits.schedule(screen, AREA);
            assertTrue(deposits.takeReady(screen, true, false).isEmpty());
        }

        assertEquals(Optional.of(AREA), deposits.takeReady(screen, false, false));
        assertTrue(deposits.takeReady(screen, false, false).isEmpty());
    }

    @Test
    void releasingTheButtonDoesNotTakeTheStackOnTheCursor() {
        deposits.schedule(screen, AREA);

        assertTrue(deposits.takeReady(screen, false, true).isEmpty());
        assertEquals(Optional.of(AREA), deposits.takeReady(screen, false, false));
    }

    @Test
    void aDifferentScreenCannotUseThePendingSort() {
        deposits.schedule(screen, AREA);

        assertTrue(deposits.takeReady(new Object(), false, false).isEmpty());
    }

    @Test
    void closingTheScreenCancelsThePendingSortEvenOnTheSameScreenObject() {
        deposits.schedule(screen, AREA);
        deposits.close(screen);

        assertTrue(deposits.takeReady(screen, false, false).isEmpty());
    }
}
