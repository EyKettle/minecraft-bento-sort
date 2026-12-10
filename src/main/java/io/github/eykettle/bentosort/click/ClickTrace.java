package io.github.eykettle.bentosort.click;

import java.util.ArrayList;
import java.util.List;

/** Replays a free-cell plan into immutable dispatch expectations. */
public final class ClickTrace {
    private ClickTrace() {
    }

    public static List<ClickStep> of(CursorInventory initial, List<Click> clicks) {
        CursorInventory walk = initial.copy();
        List<ClickStep> steps = new ArrayList<>(clicks.size());
        for (Click click : clicks) {
            var slot = walk.at(click.cell());
            var cursor = walk.carried();
            walk.apply(click);
            steps.add(new ClickStep(click, slot, cursor, walk.at(click.cell()), walk.carried()));
        }
        return List.copyOf(steps);
    }
}
