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
 * <p>The caller supplies send permission from its dispatch schedule. A local
 * prediction is not an acknowledgement, and this queue does not infer readiness
 * from the menu's contents.
 */
public final class ClickSession {

    /** What the caller should do now. */
    public sealed interface Step {

        /** Send this click under the caller's dispatch schedule. */
        record Send(Click click) implements Step {
        }

        /** The dispatch schedule permits no send; ask again after the next tick. */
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
    private Step.Abandoned abandoned;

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
     * @param sendAllowed        whether the dispatch schedule permits another click
     */
    public Step advance(int currentContainerId, boolean screenOpen, boolean sendAllowed) {
        if (abandoned != null) {
            return abandoned;
        }
        if (!screenOpen || currentContainerId != containerId) {
            abandoned = new Step.Abandoned(screenOpen
                    ? "a different container opened" : "the container screen closed");
            return abandoned;
        }
        if (next >= pending.size()) {
            return new Step.Done();
        }
        if (!sendAllowed) {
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
