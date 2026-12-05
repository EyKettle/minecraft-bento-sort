package io.github.eykettle.bentosort.click;

/**
 * Says when the container has caught up with the last click.
 *
 * <p>A click is sent to the server and answered later, so the next click has to
 * wait. Waiting for a fixed number of ticks either stalls a fast connection or
 * overtakes a slow one; what actually tells the truth is the container itself. The
 * caller hands over a fingerprint of what it sees — every slot plus the stack on the
 * cursor, because a click that only picks something up changes no slot — and the
 * container counts as caught up once that fingerprint differs from the one taken
 * when the click went out.
 *
 * <p>A server that never answers would stall the plan forever, so a click that
 * changes nothing within {@link #timeoutTicks()} ticks is taken as landed. The
 * timeout is the fallback, not the rule: a click that genuinely changes nothing is
 * rare enough that waiting on it costs more than moving on.
 */
public final class SettleDetector {

    private final int timeoutTicks;
    private String fingerprintAtSend;
    private int ticksWaited;

    /**
     * @param timeoutTicks how long to wait for a change before assuming the click
     *                     landed without one
     */
    public SettleDetector(int timeoutTicks) {
        if (timeoutTicks < 1) {
            throw new IllegalArgumentException("timeoutTicks must be positive, was " + timeoutTicks);
        }
        this.timeoutTicks = timeoutTicks;
    }

    /** How long to wait for a change before assuming the click landed. */
    public int timeoutTicks() {
        return timeoutTicks;
    }

    /** Records the container as it was when a click went out. */
    public void markSent(String fingerprint) {
        this.fingerprintAtSend = fingerprint;
        this.ticksWaited = 0;
    }

    /** Counts one tick of waiting. */
    public void tick() {
        ticksWaited++;
    }

    /** Whether the container has caught up with the click that went out. */
    public boolean isSettled(String fingerprint) {
        if (fingerprintAtSend == null) {
            return true;
        }
        return !fingerprintAtSend.equals(fingerprint) || ticksWaited >= timeoutTicks;
    }
}
