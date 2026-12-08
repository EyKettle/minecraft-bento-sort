package io.github.eykettle.bentosort.deposit;

import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.Optional;

/** One follow-up for the transfers made in a gesture, owned by the screen that received it. */
public final class DepositFollowUp<S> {

    private S screen;
    private SortableArea area;

    public void schedule(S screen, SortableArea area) {
        this.screen = screen;
        this.area = area;
    }

    public boolean isFor(S screen) {
        return area != null && this.screen == screen;
    }

    public Optional<SortableArea> takeReady(S screen, boolean dragging, boolean carrying) {
        if (!isFor(screen) || dragging || carrying) {
            return Optional.empty();
        }
        SortableArea ready = area;
        close(screen);
        return Optional.of(ready);
    }

    public void close(S screen) {
        if (isFor(screen)) {
            this.screen = null;
            area = null;
        }
    }
}
