package io.github.eykettle.bentosort.layout;

/**
 * The cell grid a container presents, indexed the way a menu lists its slots:
 * {@code row * width + column}, counting from the top-left cell.
 */
public record ContainerShape(int width, int height) {

    public ContainerShape {
        if (width < 1) {
            throw new IllegalArgumentException("width must be at least 1, was " + width);
        }
        if (height < 1) {
            throw new IllegalArgumentException("height must be at least 1, was " + height);
        }
    }

    public int cellCount() {
        return width * height;
    }

    public int indexOf(int column, int row) {
        if (column < 0 || column >= width) {
            throw new IndexOutOfBoundsException(
                    "column " + column + " outside 0.." + (width - 1));
        }
        if (row < 0 || row >= height) {
            throw new IndexOutOfBoundsException(
                    "row " + row + " outside 0.." + (height - 1));
        }
        return row * width + column;
    }

    public boolean isSingleRow() {
        return height == 1;
    }
}
