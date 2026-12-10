package io.github.eykettle.bentosort.click;

import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.plan.SlotTarget.SlotState;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Item limits and the occupied-exchange behavior captured for one operation. */
public record ClickRules(ToIntFunction<StackKey> limits, Predicate<StackKey> bundles) {
    public ClickRules {
        Objects.requireNonNull(limits, "limits");
        Objects.requireNonNull(bundles, "bundles");
    }

    public static ClickRules ordinary(ToIntFunction<StackKey> limits) {
        return new ClickRules(limits, ignored -> false);
    }

    private boolean involvesBundle(SlotState slot, SlotState cursor) {
        return slot.isOccupied() && bundles.test(slot.item())
                || cursor.isOccupied() && bundles.test(cursor.item());
    }

    public ClickButton exchangeButton(SlotState slot, SlotState cursor) {
        return slot.isOccupied() && cursor.isOccupied() && !slot.item().equals(cursor.item())
                && involvesBundle(slot, cursor) ? ClickButton.RIGHT : ClickButton.LEFT;
    }

    /** Bundle storage gestures are outside the safe sorting model. */
    public boolean permits(Click click, SlotState slot, SlotState cursor) {
        if (!involvesBundle(slot, cursor)) {
            return true;
        }
        if (click.button() == ClickButton.LEFT) {
            return !slot.isOccupied() || !cursor.isOccupied();
        }
        return slot.isOccupied() && cursor.isOccupied() && !slot.item().equals(cursor.item());
    }
}
