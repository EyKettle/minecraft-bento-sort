package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.SortMessages;
import io.github.eykettle.bentosort.plan.SortRequest;
import java.util.Optional;

/**
 * The words that go with asking to sort a screen this mod will not sort.
 *
 * <p>Each refusal says what the screen is, because that is what the player can check
 * against what they are looking at. A refusal that only said no would leave them
 * guessing which of several reasons applied.
 */
final class Refusals {

    private Refusals() {
    }

    /** What to say about an aim that found no area, if anything. */
    static Optional<SortMessages.Message> of(SortRequest.Aim aim) {
        if (aim instanceof SortRequest.Aim.Crafting) {
            return Optional.of(new SortMessages.Message("bento-sort.notice.crafting"));
        }
        if (aim instanceof SortRequest.Aim.Unknown) {
            return Optional.of(new SortMessages.Message("bento-sort.notice.unknown-menu"));
        }
        if (aim instanceof SortRequest.Aim.NoGrid) {
            return Optional.of(new SortMessages.Message("bento-sort.notice.no-grid"));
        }
        return Optional.empty();
    }
}
