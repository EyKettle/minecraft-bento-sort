package io.github.eykettle.bentosort.click;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Holds a plan back until the container settles, and drops it when the container goes. */
class ClickSessionTest {

    private static List<Click> threeClicks() {
        List<Click> clicks = new ArrayList<>();
        clicks.add(Click.left(1));
        clicks.add(Click.left(2));
        clicks.add(Click.left(3));
        return clicks;
    }

    @Test
    void aSettledContainerEarnsTheFirstClick() {
        ClickSession session = ClickSession.of(7, threeClicks());
        ClickSession.Step step = session.advance(7, true, true);
        assertEquals(Click.left(1), assertInstanceOf(ClickSession.Step.Send.class, step).click());
    }

    @Test
    void anUnsettledContainerEarnsNothing() {
        ClickSession session = ClickSession.of(7, threeClicks());
        ClickSession.Step step = session.advance(7, true, false);
        assertInstanceOf(ClickSession.Step.Wait.class, step);
        assertEquals(0, session.sent());
    }

    @Test
    void everyClickComesOutOnceInOrder() {
        ClickSession session = ClickSession.of(7, threeClicks());
        List<Click> sent = new ArrayList<>();
        for (int guard = 0; guard < 20; guard++) {
            ClickSession.Step step = session.advance(7, true, true);
            if (step instanceof ClickSession.Step.Send send) {
                sent.add(send.click());
            } else {
                assertInstanceOf(ClickSession.Step.Done.class, step);
                break;
            }
        }
        assertEquals(threeClicks(), sent);
        assertEquals(3, session.sent());
        assertEquals(3, session.total());
    }

    @Test
    void aClosedScreenDropsTheRest() {
        ClickSession session = ClickSession.of(7, threeClicks());
        session.advance(7, true, true);
        ClickSession.Step step = session.advance(7, false, true);
        assertEquals("the container screen closed",
                assertInstanceOf(ClickSession.Step.Abandoned.class, step).reason());
        assertEquals(step, session.advance(7, true, true));
        assertEquals(1, session.sent());
    }

    @Test
    void anotherContainerDropsTheRest() {
        ClickSession session = ClickSession.of(7, threeClicks());
        session.advance(7, true, true);
        ClickSession.Step step = session.advance(9, true, true);
        assertEquals("a different container opened",
                assertInstanceOf(ClickSession.Step.Abandoned.class, step).reason());
        assertEquals(step, session.advance(7, true, true));
        assertEquals(1, session.sent());
    }

    @Test
    void aFinishedPlanKeepsSayingItIsDone() {
        ClickSession session = ClickSession.of(7, threeClicks());
        for (int guard = 0; guard < 10; guard++) {
            session.advance(7, true, true);
        }
        assertInstanceOf(ClickSession.Step.Done.class, session.advance(7, true, true));
        assertInstanceOf(ClickSession.Step.Done.class, session.advance(7, true, false));
    }
}
