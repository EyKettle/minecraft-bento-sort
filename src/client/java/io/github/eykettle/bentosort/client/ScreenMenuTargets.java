package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.slots.OpenedMenu;
import java.util.Optional;

final class ScreenMenuTargets {

    private ScreenMenuTargets() {
    }

    /** The creative inventory tab displays unindexed wrappers around the real inventory menu. */
    static <M> Optional<M> manualSortMenu(M opened, M inventory, boolean creativeScreen,
            boolean inventoryTab, boolean inputCaptured) {
        if (inputCaptured || creativeScreen && !inventoryTab) {
            return Optional.empty();
        }
        return Optional.of(creativeScreen ? inventory : opened);
    }

    static Optional<OpenedMenu> openSortMenu(OpenedMenu opened, boolean creativeScreen) {
        return creativeScreen ? Optional.empty() : Optional.of(opened);
    }
}
