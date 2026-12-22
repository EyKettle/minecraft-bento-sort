package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.slots.MenuKind;
import io.github.eykettle.bentosort.slots.OpenedMenu;
import java.util.Optional;

final class ScreenMenuTargets {

    private ScreenMenuTargets() {
    }

    static Optional<OpenedMenu> manualSortMenu(OpenedMenu opened, boolean creativeScreen,
            boolean inventoryTab) {
        if (!creativeScreen) {
            return Optional.of(opened);
        }
        if (!inventoryTab) {
            return Optional.empty();
        }
        return Optional.of(new OpenedMenu(MenuKind.OWN_INVENTORY, opened.slots(),
                opened.playerContainer()));
    }

    static Optional<OpenedMenu> openSortMenu(OpenedMenu opened, boolean creativeScreen) {
        return creativeScreen ? Optional.empty() : Optional.of(opened);
    }
}
