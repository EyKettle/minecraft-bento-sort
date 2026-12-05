package io.github.eykettle.bentosort.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * The hook a mod list reads to know a mod has a settings screen.
 *
 * <p>This class references Mod Menu's types, so it may only be loaded when Mod Menu
 * is installed. Nothing in this mod refers to it: the reference is the {@code modmenu}
 * entrypoint in {@code fabric.mod.json}, and it is Mod Menu that asks the loader for
 * that key. A mod without Mod Menu never triggers the lookup, so the class is never
 * loaded and its missing imports never matter.
 *
 * <p>What it returns is a factory that answers with {@code null} when Cloth Config is
 * absent. Mod Menu reads a null screen as "this mod has no settings", which is the
 * truth in that case — the mod still sorts, and the width is still reachable from a
 * command.
 */
public final class ModMenuEntry implements ModMenuApi {

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return OptionalScreens::configScreenFor;
    }
}
