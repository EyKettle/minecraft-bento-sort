package io.github.eykettle.bentosort.deposit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.eykettle.bentosort.config.LayoutConfig;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Which route a transfer between containers takes.
 *
 * <p>There are three modes and two facts about the connection, so six cases. All six are
 * listed because the table is the whole contract: a player reads the settings help to
 * know what each mode does with and without a server that has this mod, and the code has
 * to answer each of those cells the same way the help describes it.
 *
 * <p>Two of the six move the stack in one step, one moves it in two passes, three leave
 * the click to the game. `ALWAYS` is the only mode that accepts the two-pass cost, and it
 * accepts it only where the alternative would be doing nothing.
 */
class DepositRouteTest {

    @ParameterizedTest(name = "{0} with other side has mod = {1} -> {2}")
    @CsvSource({
            "OFF,         true,  VANILLA",
            "OFF,         false, VANILLA",
            "PERFORMANCE, true,  SERVER",
            "PERFORMANCE, false, VANILLA",
            "ALWAYS,      true,  SERVER",
            "ALWAYS,      false, CLIENT",
    })
    void everyModeAndConnectionHasOneAnswer(DepositMode mode, boolean otherSideHasMod,
            DepositRoute expected) {
        assertEquals(expected, DepositRoute.choose(mode, otherSideHasMod));
    }

    @Test
    void aModeIsReadFromTheDeployedJsonToken() {
        Map.of("ALWAYS", DepositMode.ALWAYS, "PERFORMANCE", DepositMode.PERFORMANCE,
                "OFF", DepositMode.OFF).forEach((token, expected) -> {
                    var read = LayoutConfig.parse("{\"depositMode\":\"" + token + "\"}");
                    assertTrue(read.isClean(), read.problems().toString());
                    assertEquals(expected, read.config().depositMode());
                    var roundTrip = LayoutConfig.parse(read.config().toJson());
                    assertTrue(roundTrip.isClean(), roundTrip.problems().toString());
                    assertEquals(expected, roundTrip.config().depositMode());
                });
    }
}
