package io.github.eykettle.bentosort.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * The screens this mod offers, and whether the library behind one is installed.
 *
 * <p>The mod works without either one of them: a sort reads a container and sends
 * clicks, and the width policy can be changed from a command. Cloth Config adds a
 * screen for the one setting that is a choice; Mod Menu adds the button that reaches
 * it from the mod list. Both are worth having and neither is worth requiring, because
 * requiring one means a player who installed this mod alone cannot start the game.
 *
 * <p>The check is by mod id rather than by catching a failure. Loading a class that
 * references a missing library throws, and by then it is too late to offer anything
 * else; asking whether the mod is present is the only question that can be answered
 * before the class is touched.
 */
final class OptionalScreens {

    private static final String CLOTH_CONFIG = "cloth-config";

    /** A screen asked for this tick that has to wait for the next one. */
    private static Screen pending;

    private OptionalScreens() {
    }

    /** Whether a settings screen can be built at all. */
    static boolean hasConfigScreen() {
        return FabricLoader.getInstance().isModLoaded(CLOTH_CONFIG);
    }

    /**
     * The settings screen, or null when Cloth Config is not installed.
     *
     * <p>A null answer is what a mod list reads as "this mod has no settings", which
     * is the truth in that case. When Cloth Config is absent the call returns before
     * {@link ConfigScreen} is named, so that class is never loaded.
     */
    static Screen configScreenFor(Screen parent) {
        if (!hasConfigScreen()) {
            return null;
        }
        return ConfigScreen.build(parent);
    }

    /**
     * Asks for the settings screen to be opened, or says why it cannot be.
     *
     * <p>Called from a command, which is a path that exists whether the mod list does
     * or not. A player without Cloth Config still has the commands; the sentence they
     * read names the mod they would need rather than failing silently.
     *
     * <p>The screen is not shown here. A command runs inside the chat screen's submit
     * handler, and that handler closes the chat screen as soon as it returns — so a
     * screen opened now is replaced by nothing before it is ever drawn. The request is
     * held until the next tick, which is the first moment the chat screen is really
     * gone.
     */
    static boolean open(Screen parent) {
        Screen built = configScreenFor(parent);
        if (built == null) {
            return false;
        }
        pending = built;
        return true;
    }

    /** Shows a screen a command asked for, once the chat screen has finished closing. */
    static void openPending() {
        if (pending == null) {
            return;
        }
        Screen screen = pending;
        pending = null;
        Minecraft.getInstance().setScreenAndShow(screen);
    }
}
