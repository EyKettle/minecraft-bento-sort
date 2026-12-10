package io.github.eykettle.bentosort.plan;

import java.util.Optional;

/**
 * The words a player reads about a sort, in one place.
 *
 * <p>Every path that ends without the container being rearranged says so, and says
 * why: a player who presses sort and sees nothing happen cannot tell an already
 * tidy chest from a broken mod. A sort that succeeds says nothing — the container
 * itself is the answer, and a line of text over it would be noise the player has to
 * wait out.
 *
 * <p>Text is carried as translation keys rather than as English so both languages
 * the mod ships reach the player from the same place.
 */
public final class SortMessages {

    private SortMessages() {
    }

    /** The line for a decision that produced no clicks. */
    public static Optional<Message> forDecision(SortDecision decision) {
        if (decision instanceof SortDecision.AlreadyArranged) {
            return Optional.of(new Message("bento-sort.notice.already-arranged"));
        }
        if (decision instanceof SortDecision.DoesNotFit doesNotFit) {
            return Optional.of(new Message("bento-sort.notice.does-not-fit",
                    doesNotFit.needed(), doesNotFit.available()));
        }
        if (decision instanceof SortDecision.UnresolvedFamily unresolved) {
            return Optional.of(new Message("bento-sort.notice.unresolved-family",
                    unresolved.item().toString()));
        }
        if (decision instanceof SortDecision.CannotRearrange) {
            return Optional.of(new Message("bento-sort.notice.cannot-rearrange"));
        }
        return Optional.empty();
    }

    /** What a sort has to say about a container, ready to be drawn. */
    public record Message(String key, Object... arguments) {

        public Message {
            arguments = arguments.clone();
        }
    }
}
