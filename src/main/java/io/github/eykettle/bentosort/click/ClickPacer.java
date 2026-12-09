package io.github.eykettle.bentosort.click;

/** Shares the paced-send limit across every run in one client tick. */
public final class ClickPacer {

    private boolean pacedSent;

    public void beginTick() {
        pacedSent = false;
    }

    public boolean canSend(ClickPace pace) {
        return pace == ClickPace.INSTANT || !pacedSent;
    }

    public void sent(ClickPace pace) {
        if (pace == ClickPace.PACED) {
            pacedSent = true;
        }
    }
}
