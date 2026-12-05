package io.github.eykettle.bentosort.slots;

/**
 * A menu slot as the container screen places it: the index the menu addresses it
 * by, and the pixel position its icon is drawn at.
 *
 * <p>Two slots sharing an {@code x} stand in the same column; two sharing a
 * {@code y} stand in the same row. Nothing else about the pixel values matters —
 * only which slots line up, so a screen with unusual spacing still reads right.
 */
public record PlacedSlot(int menuIndex, int x, int y) {

    public PlacedSlot {
        if (menuIndex < 0) {
            throw new IllegalArgumentException("menuIndex must not be negative, was " + menuIndex);
        }
    }
}
