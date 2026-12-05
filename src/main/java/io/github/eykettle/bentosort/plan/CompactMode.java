package io.github.eykettle.bentosort.plan;

/**
 * How tightly the player wants a container packed when there is room to spare.
 *
 * <p>A level of compression is only ever about space: a container that cannot hold
 * every item type separately is folded whether the player asked for it or not. This
 * value says what to do with the room that is left — keep every item type apart, let
 * a family share a region, or let tag groups share one.
 *
 * <p>It is a starting point rather than a ceiling. A player who asks for separate
 * regions and then fills the box with forty item types still gets a usable layout,
 * because the planner steps down from wherever it started.
 */
public enum CompactMode {

    /** Fold only when the container would otherwise not fit. */
    AUTO(CompressionLevel.SEPARATE),

    /** Fold families even when there is room, so a family reads as one block. */
    FAMILY(CompressionLevel.FAMILY),

    /** Fold tag groups even when there is room, for the densest legible layout. */
    ALL(CompressionLevel.TAG_GROUP);

    private final CompressionLevel startingLevel;

    CompactMode(CompressionLevel startingLevel) {
        this.startingLevel = startingLevel;
    }

    /** The level a layout starts at, before any stepping down for want of room. */
    public CompressionLevel startingLevel() {
        return startingLevel;
    }
}
