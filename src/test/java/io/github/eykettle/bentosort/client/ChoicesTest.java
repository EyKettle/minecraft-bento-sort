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

    /**
     * A setting is named in the file, on the screen and in a command, and one setting
     * reads as one thing only when all three say the same word. The label the screen
     * shows must therefore carry the setting's own name — the one the file holds and
     * the command takes as an argument — rather than a synonym chosen for the screen.
     */
    @Test
    void aSettingLabelCarriesTheNameTheFileAndTheCommandUse() {
        String lang = readLang("en_us.json");

        for (String setting : new String[]{"width-policy", "pace", "compact", "families"}) {
            String label = jsonValue(lang, "bento-sort.config." + setting);
            String name = setting.replace("width-policy", "width").replace("-", "");
            assertTrue(label.toLowerCase(java.util.Locale.ROOT).contains(name),
                    "the label for " + setting + " should say \"" + name + "\", was \""
                            + label + "\"");
        }
    }

    /** The string a language file holds for one key, for the assertions above. */
    private static String jsonValue(String lang, String key) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"")
                .matcher(lang);
        assertTrue(matcher.find(), "the language file should name " + key);
        return matcher.group(1);
    }
}
