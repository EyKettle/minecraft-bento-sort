package io.github.eykettle.bentosort.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * Entry point of the client half of Bento Sort.
 *
 * <p>The mod is client-only: it reads a container's slots out of the menu the player
 * already has open and sends ordinary slot clicks back, so a server needs nothing
 * installed for it to work.
 *
 * <p>Two bindings are registered rather than one, so the game's own controls screen
 * can show and change both. They both start on R, and the control key tells them
 * apart at press time: the game's key bindings hold one key each and cannot express
 * a chord, so the chord is read from the event. A player who moves the strip sort to
 * a key of its own gets it without holding control, because a binding that names a
 * key of its own should not also demand a modifier.
 */
public final class BentoSortClient implements ClientModInitializer {

    /** The binding that sorts the whole container. */
    static KeyMapping sortAll;

    /** The binding that sorts only the strip under the pointer. */
    static KeyMapping sortStrip;

    /**
     * The configuration screen, for a mod list to open.
     *
     * <p>The screen is built on demand rather than held: a player who opens it twice
     * should see what is in the file now, not what was in it when the game started.
     */
    public static net.minecraft.client.gui.screens.Screen configScreen(
            net.minecraft.client.gui.screens.Screen parent) {
        return ConfigScreen.build(parent);
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("bento-sort", "sorting"));
        sortAll = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bento-sort.sort",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_R,
                category));
        sortStrip = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bento-sort.sort-strip",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_R,
                category));
        ScreenHooks.install();
        ScreenHooks.loadConfig();
        Commands.register();
    }

    /**
     * Which sort a press asks for, or none.
     *
     * <p>Control turns either binding into a strip sort. Without control the strip
     * binding still sorts a strip: a player who gave it a key of its own meant that
     * key to do the job on its own.
     */
    static Press pressOf(boolean controlDown, boolean allMatches, boolean stripMatches) {
        if (controlDown && (allMatches || stripMatches)) {
            return Press.STRIP;
        }
        if (allMatches) {
            return Press.WHOLE;
        }
        if (stripMatches) {
            return Press.STRIP;
        }
        return Press.NONE;
    }

    /** What a key press asked for. */
    enum Press {
        NONE,
        WHOLE,
        STRIP
    }
}
