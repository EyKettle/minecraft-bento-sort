package io.github.eykettle.bentosort.click;

import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.Objects;

/** One allowed click and the only slot/cursor states it is expected to change. */
public record ClickStep(Click click, SlotState slotBefore, SlotState cursorBefore,
        SlotState slotAfter, SlotState cursorAfter) {
    public ClickStep {
        Objects.requireNonNull(click, "click");
        Objects.requireNonNull(slotBefore, "slotBefore");
        Objects.requireNonNull(cursorBefore, "cursorBefore");
        Objects.requireNonNull(slotAfter, "slotAfter");
        Objects.requireNonNull(cursorAfter, "cursorAfter");
    }

    public ClickStep onCell(int cell) {
        return new ClickStep(new Click(cell, click.button()), slotBefore, cursorBefore,
                slotAfter, cursorAfter);
    }

    public boolean matchesBefore(SlotState slot, SlotState cursor) {
        return slotBefore.equals(slot) && cursorBefore.equals(cursor);
    }

    public boolean matchesAfter(SlotState slot, SlotState cursor) {
        return slotAfter.equals(slot) && cursorAfter.equals(cursor);
    }
}
