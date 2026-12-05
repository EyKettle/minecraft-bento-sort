package io.github.eykettle.bentosort.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/**
 * The one place a setting's choices get their names.
 *
 * <p>A choice is named twice on the settings screen: in the dropdown, and as the first
 * word of the line of help that explains it. Spelling it out in two places is how a
 * dropdown ends up saying {@code GREEDY} beside help that says {@code Greedy}, so both
 * are built from the constants themselves and neither keeps its own copy.
 *
 * <p>The name is the constant's own name, because that is the token a player types
 * after {@code /bentosort width} and the token the file holds. A setting reads as one
 * thing only when every place that names it says the same word.
 */
final class Choices {

    private Choices() {
    }

    /** A choice's name, as the dropdown and the file and a command all write it. */
    static String nameOf(Enum<?> choice) {
        return choice.name();
    }

    /** The dropdown label for one choice. */
    static Component labelOf(Enum<?> choice) {
        return Component.literal(nameOf(choice));
    }

    /**
     * Every choice's help line, each led by its own name.
     *
     * <p>All of them rather than only the selected one, so a player can compare before
     * choosing; each is built from its constant, so no line can outlive the name it
     * describes.
     */
    static Component[] helpFor(Enum<?>[] choices, String keyPrefix) {
        List<Component> lines = new ArrayList<>(choices.length);
        for (Enum<?> choice : choices) {
            lines.add(Component.translatable(
                    keyPrefix + nameOf(choice).toLowerCase(Locale.ROOT), nameOf(choice)));
        }
        return lines.toArray(new Component[0]);
    }
}
