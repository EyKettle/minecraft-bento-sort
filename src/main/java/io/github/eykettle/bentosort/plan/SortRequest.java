package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.slots.MenuKind;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.Optional;

/**
 * Which slots a request to sort covers, what started it, and whether words are owed.
 *
 * <p>The area is settled here, before a run starts, and carried in the request. A run
 * that looked the container up again when it began would be answering a question its
 * caller had already answered, and the two can only disagree.
 */
public record SortRequest(SortableArea area, int hoveredCell, boolean wholeContainer,
        SortTrigger trigger) {

    public SortRequest {
        if (area == null) {
            throw new IllegalArgumentException("a request needs an area");
        }
        if (trigger == null) {
            throw new IllegalArgumentException("a request needs a trigger");
        }
    }

    /** The request a key press makes, which is always answered. */
    public static SortRequest press(SortableArea area, int hoveredCell,
            boolean wholeContainer) {
        return new SortRequest(area, hoveredCell, wholeContainer, SortTrigger.PRESS);
    }

    /** The request opening a container makes, which is not answered. */
    public static SortRequest onOpen(SortableArea area) {
        return new SortRequest(area, -1, true, SortTrigger.OPEN);
    }

    /**
     * The request a sort that follows a deposit makes, which is not answered either.
     *
     * <p>It is a separate reason from opening a container even though both stay silent:
     * the two would answer the same way today and differ the moment either question is
     * asked again.
     */
    public static SortRequest afterTransfer(SortableArea area) {
        return new SortRequest(area, -1, true, SortTrigger.TRANSFER);
    }

    /** Whether a run that cannot proceed owes the player a line of text. */
    public boolean announce() {
        return trigger.answers();
    }

    /**
     * What a screen allows.
     *
     * <p>Three of the four answers are refusals, and they are refusals for different
     * reasons, because a player is owed the difference: a crafting screen holds a task,
     * a screen this mod has never met might be anything, and storage whose slots do not
     * line up is storage this mod cannot lay out.
     */
    public sealed interface Aim {

        /** A rectangle of slots a sort may touch. */
        record Area(SortableArea area) implements Aim {
        }

        /** A screen built around a grid or inputs whose order carries meaning. */
        record Crafting() implements Aim {
        }

        /** A screen this mod has no answer for. */
        record Unknown() implements Aim {
        }

        /** Storage, or the player's inventory, whose slots do not form a rectangle. */
        record NoGrid() implements Aim {
        }
    }

    /**
     * What this screen allows, read from one snapshot of it.
     *
     * @param menu         one read of the open menu
     * @param hovered      the menu slot under the pointer, or a negative number for none
     * @param allowUnknown whether a screen this mod does not know may be treated as
     *                     storage. The player's configuration decides: another mod's
     *                     machine is usually a container, and guessing wrong rearranges
     *                     something the player did not mean.
     */
    public static Aim aim(OpenedMenu menu, int hovered, boolean allowUnknown) {
        if (menu.kind() == MenuKind.CRAFTING) {
            return new Aim.Crafting();
        }
        if (menu.kind() == MenuKind.UNKNOWN && !allowUnknown) {
            return new Aim.Unknown();
        }
        boolean ownInventory = menu.kind() == MenuKind.OWN_INVENTORY;
        int container = SortableArea.containerMeant(
                menu.slots(), hovered, menu.playerContainer(), ownInventory);
        return SortableArea.of(menu.slots(), container, menu.playerContainer())
                .<Aim>map(Aim.Area::new)
                .orElseGet(Aim.NoGrid::new);
    }

    /** The area a run works on, if this aim found one. */
    public static Optional<SortableArea> areaOf(Aim aim) {
        return aim instanceof Aim.Area chosen ? Optional.of(chosen.area()) : Optional.empty();
    }
}
