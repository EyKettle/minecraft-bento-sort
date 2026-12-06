package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.LayoutSettings;
import io.github.eykettle.bentosort.plan.SortMessages;
import io.github.eykettle.bentosort.plan.SortRequest;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.SortableArea;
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

    /**
     * What a screen allows, worked out from one read of it.
     *
     * <p>Every path that acts on a container comes through here: a key press, a sort
     * that follows a deposit, a sort on open, and the deposit itself. One place rather
     * than a check per path, because the paths differ in what they do and not in what
     * they are allowed to do — a check repeated at each of them is a check one of them
     * will eventually miss, and the one that missed is the one that rearranges a
     * crafting grid mid-recipe.
     */
    static SortRequest.Aim aim(OpenedMenu menu, int hovered, LayoutSettings settings) {
        return SortRequest.aim(menu, hovered, settings.sortUnknownMenus());
    }

    /** The area a path may work on, or nothing when the screen is one this mod leaves alone. */
    static Optional<SortableArea> area(OpenedMenu menu, int hovered, LayoutSettings settings) {
        return SortRequest.areaOf(aim(menu, hovered, settings));
    }
}
