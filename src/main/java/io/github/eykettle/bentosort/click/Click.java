package io.github.eykettle.bentosort.click;

/**
 * One slot click a sort makes.
 *
 * @param cell   grid cell the click lands on
 * @param button the mouse button it uses
 */
public record Click(int cell, ClickButton button) {

    public static Click left(int cell) {
        return new Click(cell, ClickButton.LEFT);
    }

    public static Click right(int cell) {
        return new Click(cell, ClickButton.RIGHT);
    }
}
