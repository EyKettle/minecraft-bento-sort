package io.github.eykettle.bentosort.click;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Waits for a container to catch up with a click, with a timeout as the fallback. */
class SettleDetectorTest {

    @Test
    void aFreshDetectorHasNothingToWaitFor() {
        SettleDetector detector = new SettleDetector(40);
        assertTrue(detector.isSettled("anything"));
    }

    @Test
    void aChangedContainerSettlesImmediately() {
        SettleDetector detector = new SettleDetector(40);
        detector.markSent("before");
        assertFalse(detector.isSettled("before"));
        assertTrue(detector.isSettled("after"));
    }

    @Test
    void anUnchangedContainerSettlesWhenTheTimeoutRuns() {
        SettleDetector detector = new SettleDetector(3);
        detector.markSent("before");
        assertFalse(detector.isSettled("before"));
        detector.tick();
        detector.tick();
        assertFalse(detector.isSettled("before"));
        detector.tick();
        assertTrue(detector.isSettled("before"));
    }

    @Test
    void aTimeoutOfOneTickDoesNotStall() {
        SettleDetector detector = new SettleDetector(1);
        detector.markSent("before");
        detector.tick();
        assertTrue(detector.isSettled("before"));
    }

    @Test
    void markingAgainStartsOver() {
        SettleDetector detector = new SettleDetector(5);
        detector.markSent("one");
        detector.tick();
        detector.tick();
        detector.markSent("two");
        assertFalse(detector.isSettled("two"));
        assertTrue(detector.isSettled("three"));
    }
}
