package io.github.eykettle.bentosort.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

/**
 * A binding that is read with a modifier held, and says so on the controls screen.
 *
 * <p>The game's key bindings hold one key each and have no notion of a chord: a
 * binding stores a key, and the controls screen prints that key. So a second sort
 * bound to the same key as the first would be listed as the same letter twice, and
 * a player reading the list would have no way to tell which press does which.
 *
 * <p>The chord itself is real — the modifier is read from the key event when the
 * press happens. What is missing is only the label, so only the label is changed
 * here: the binding still stores one key, the game still saves and rebinds it as
 * one key, and this class answers with the chord written around it.
 *
 * <p>The modifier is shown only while the two bindings still share a key. A player
 * who gives this sort a key of its own does not have to hold anything to use it, so
 * naming a modifier there would describe a chord the mod no longer asks for.
 */
final class ChordKeyMapping extends KeyMapping {

    private static final String CHORD_KEY = "bento-sort.key.chord";

    private final Supplier<KeyMapping> partner;

    /**
     * @param name     the translation key of the binding's name
     * @param keyCode  the key the chord is pressed on
     * @param category the controls-screen category
     * @param partner  the binding this one shares its key with, read lazily because
     *                 the two bindings refer to each other
     */
    ChordKeyMapping(String name, int keyCode, Category category, Supplier<KeyMapping> partner) {
        super(name, InputConstants.Type.KEYBOARD, keyCode, category);
        this.partner = partner;
    }

    @Override
    public Component getTranslatedKeyMessage() {
        Component own = super.getTranslatedKeyMessage();
        KeyMapping other = partner.get();
        if (other == null || isUnbound() || !same(other)) {
            return own;
        }
        return Component.translatable(CHORD_KEY, own);
    }
}
