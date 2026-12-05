package io.github.eykettle.bentosort.click;

import java.util.ArrayList;
import java.util.List;

/**
 * Carries a plan's clicks out one at a time, and stops the moment the container
 * it was made for is gone.
 *
 * <p>A click sent into a container the player has since replaced lands in the
 * wrong menu, so a plan is tied to the {@code containerId} it was made for and to
 * nothing else. When the player closes the screen or opens another container, the
 * rest of the plan is dropped: the remaining clicks were computed against contents
 * that no longer exist, and finishing them would scramble whatever the player is
 * looking at now.
 *
 * <p>The session also holds the plan back until the game has caught up with the
 * previous click. The server applies a click and reports the new contents on its own
 * schedule; sending the next click before that report arrives makes the server judge
 * it against the contents from before, and a stack the plan expects on the cursor
 * turns out not to be there. So the caller asks for a step as often as it likes, and
 * only a settled container earns one.
 */
public final class ClickSession {

    /** What the caller should do now. */
    public sealed interface Step {

        /** Send this click, then wait for the container to settle again. */
        record Send(Click click) implements Step {
        }

        /** The previous click has not landed yet; ask again after the next tick. */
        record Wait() implements Step {
        }

        /** Every click has been sent. */
        record Done() implements Step {
        }

        /** The plan was dropped before it finished. */
        record Abandoned(String reason) implements Step {
        }
    }

    private final int containerId;
    private final List<Click> pending;
    private int next;

    private ClickSession(int containerId, List<Click> clicks) {
        this.containerId = containerId;
        this.pending = new ArrayList<>(clicks);
    }

    /** A session that will carry these clicks into this container. */
    public static ClickSession of(int containerId, List<Click> clicks) {
        if (clicks.isEmpty()) {
            throw new IllegalArgumentException("a session needs at least one click");
        }
        return new ClickSession(containerId, clicks);
    }

    /**
     * Asks what to do next.
     *
     * @param currentContainerId the id of the menu the player has open now
     * @param screenOpen         whether the container screen is still up
     * @param settled            whether the last click's result has arrived
     */
    public Step advance(int currentContainerId, boolean screenOpen, boolean settled) {
        if (!screenOpen) {
            return new Step.Abandoned("the container screen closed");
        }
        if (currentContainerId != containerId) {
            return new Step.Abandoned("a different container opened");
        }
        if (next >= pending.size()) {
            return new Step.Done();
        }
        if (!settled) {
            return new Step.Wait();
        }
        return new Step.Send(pending.get(next++));
    }

    /** How many clicks have been handed out. */
    public int sent() {
        return next;
    }

    /** How many clicks the plan holds in all. */
    public int total() {
        return pending.size();
    }
}
