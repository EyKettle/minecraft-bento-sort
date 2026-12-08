package io.github.eykettle.bentosort.client;

import java.util.Arrays;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** A settings control whose buttons and help share the same translated labels. */
final class Choices {

    private final String key;

    Choices(String setting) {
        key = "bento-sort.config." + setting;
    }

    Component title() {
        return Component.translatable(key);
    }

    Component labelOf(Enum<?> choice) {
        return Component.translatable(key + ".choice." + suffix(choice));
    }

    Component[] helpFor(Enum<?>[] choices) {
        return Arrays.stream(choices)
                .map(choice -> Component.translatable(key + ".tooltip." + suffix(choice),
                        labelOf(choice)))
                .toArray(Component[]::new);
    }

    private static String suffix(Enum<?> choice) {
        return choice.name().toLowerCase(Locale.ROOT);
    }
}
