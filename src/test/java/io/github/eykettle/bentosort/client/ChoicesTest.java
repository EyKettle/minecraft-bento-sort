package io.github.eykettle.bentosort.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * A setting is named in the dropdown and again in the line of help beside it.
 *
 * <p>These tests read the language file the mod ships. They pin down the rule that
 * the two spellings come from one place: every help line begins with the name as an
 * argument, so the dropdown's word and the help's word cannot be different words, and
 * a help line that hard-codes its own spelling fails here instead of shipping.
 */
class ChoicesTest {

    private static final Pattern HELP_LINE = Pattern.compile("\"%s[：:]");

    private static String readLang(String name) {
        String path = "/assets/bento-sort/lang/" + name;
        try (InputStream in = ChoicesTest.class.getResourceAsStream(path)) {
            assertTrue(in != null, "the language file should be on the classpath: " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + path, e);
        }
    }

    @Test
    void everySettingWithChoicesHeadsItsHelpWithTheChosenName() {
        for (String lang : new String[]{"en_us.json", "zh_cn.json"}) {
            Matcher matcher = HELP_LINE.matcher(readLang(lang));
            int heads = 0;
            while (matcher.find()) {
                heads++;
            }
            assertTrue(heads >= 7,
                    lang + " should head each of the seven choice help lines with %s, found "
                            + heads);
        }
    }

    @Test
    void aChoiceNameIsTheConstantItself() {
        assertEquals("GREEDY", Choices.nameOf(io.github.eykettle.bentosort.layout
                .RegionWidthPolicy.GREEDY));
        assertEquals("AUTO", Choices.nameOf(io.github.eykettle.bentosort.plan
                .CompactMode.AUTO));
        assertEquals("INSTANT", Choices.nameOf(io.github.eykettle.bentosort.click
                .ClickPace.INSTANT));
    }
}
