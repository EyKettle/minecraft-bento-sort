package io.github.eykettle.bentosort.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.deposit.DepositMode;
import io.github.eykettle.bentosort.layout.RegionWidthPolicy;
import io.github.eykettle.bentosort.plan.CompactMode;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class ChoicesTest {

    private static final Map<String, Enum<?>[]> SETTINGS = Map.of(
            "width-policy", RegionWidthPolicy.values(),
            "pace", ClickPace.values(),
            "compact", CompactMode.values(),
            "deposit-mode", DepositMode.values());

    @Test
    void everyHelpLineUsesTheLabelShownOnItsButton() {
        SETTINGS.forEach((setting, values) -> {
            Choices choices = new Choices(setting);
            Component[] help = choices.helpFor(values);
            assertEquals(values.length, help.length);
            for (int i = 0; i < values.length; i++) {
                Component label = choices.labelOf(values[i]);
                assertInstanceOf(TranslatableContents.class, label.getContents());
                assertArrayEquals(new Object[] {label}, translation(help[i]).getArgs());
            }
        });
    }

    @Test
    void bothLanguagesProvideDistinctLabelsAndHelpForEveryChoice() throws IOException {
        JsonObject english = readLang("en_us");
        JsonObject chinese = readLang("zh_cn");
        assertEquals(english.keySet(), chinese.keySet());
        SETTINGS.forEach((setting, values) -> {
            Choices choices = new Choices(setting);
            Component[] help = choices.helpFor(values);
            for (int i = 0; i < values.length; i++) {
                String label = translation(choices.labelOf(values[i])).getKey();
                String tooltip = translation(help[i]).getKey();
                String en = entry(english, label);
                String zh = entry(chinese, label);
                assertNotEquals(en, zh, label);
                assertNotEquals(values[i].name(), en, label);
                assertNotEquals(values[i].name(), zh, label);
                assertHelp(entry(english, tooltip), "%s:");
                assertHelp(entry(chinese, tooltip), "%s：");
            }
        });
    }

    @Test
    void managedDepositNamesTheChoiceThePlayerIsMaking() throws IOException {
        String title = translation(new Choices("deposit-mode").title()).getKey();
        assertEquals("Managed deposit", entry(readLang("en_us"), title));
        assertEquals("自动归纳", entry(readLang("zh_cn"), title));
    }

    private static TranslatableContents translation(Component message) {
        return assertInstanceOf(TranslatableContents.class, message.getContents());
    }

    private static void assertHelp(String value, String heading) {
        assertTrue(value.startsWith(heading), value);
        assertEquals(0, value.lastIndexOf("%s"), value);
    }

    private static String entry(JsonObject lang, String key) {
        var value = lang.get(key);
        assertNotNull(value, key);
        String text = value.getAsString();
        assertTrue(!text.isBlank(), key);
        return text;
    }

    private static JsonObject readLang(String language) throws IOException {
        String path = "/assets/bento-sort/lang/" + language + ".json";
        var stream = ChoicesTest.class.getResourceAsStream(path);
        assertNotNull(stream, path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
