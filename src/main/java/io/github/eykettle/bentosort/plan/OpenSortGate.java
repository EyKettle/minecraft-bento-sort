package io.github.eykettle.bentosort.plan;

/**
 * Decides when a container that was just opened has finished arriving and may be
 * sorted.
 *
 * <p>A chest screen opens before its contents do: the menu exists with every slot
 * empty, and the contents follow in a packet. Sorting on the frame the screen appears
 * would sort an empty chest, so the gate waits until the container has been read the
 * same way a few ticks in a row and only then hands over.
 *
 * <p>It also fires at most once per screen. A player who opens a chest, takes
 * something out and puts it back has not asked for the chest to be rearranged again;
 * re-sorting on every change would make the container move under their hand.
 */
public final class OpenSortGate {

    /** What the gate wants the caller to do this tick. */
    public enum Step {

        /** The container is still changing; ask again next tick. */
        WAIT,

        /** The container has settled and has not been sorted yet: sort it now. */
        SORT,

        /** This opening's work is consumed; there is nothing left to do. */
        SPENT,
    }

    /** The container as it was on the last observation, or null before the first. */
    private String lastSeen;

    /** How many observations in a row have read the same, the latest included. */
    private int steadyReads;

    /** Whether this opening's work has already been consumed. */
    private boolean spent;

    /**
     * Offers the container's current appearance and asks what to do.
     *
     * @param fingerprint what the container holds now, as text
     * @param settledAfter how many observations in a row that read the same count as
     *                     arrived; one means the first look is enough
     */
    public Step advance(String fingerprint, int settledAfter) {
        if (spent) {
            return Step.SPENT;
        }
        if (fingerprint == null) {
            throw new IllegalArgumentException("fingerprint may not be null");
        }
        if (settledAfter < 1) {
            throw new IllegalArgumentException("settledAfter must be at least 1");
        }
        if (fingerprint.equals(lastSeen)) {
            steadyReads++;
        } else {
            lastSeen = fingerprint;
            steadyReads = 1;
        }
        if (steadyReads < settledAfter) {
            return Step.WAIT;
        }
        spent = true;
        return Step.SORT;
    }

    /** Consumes an opening that has no eligible work. */
    public void spend() {
        spent = true;
    }

    public boolean isSpent() {
        return spent;
    }
}
