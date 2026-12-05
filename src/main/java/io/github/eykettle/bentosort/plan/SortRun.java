package io.github.eykettle.bentosort.plan;

import io.github.eykettle.bentosort.click.Click;
import io.github.eykettle.bentosort.click.ClickPace;
import io.github.eykettle.bentosort.click.ClickSession;
import io.github.eykettle.bentosort.family.StackKey;
import io.github.eykettle.bentosort.layout.Region;
import io.github.eykettle.bentosort.layout.RegionLayout;
import io.github.eykettle.bentosort.slots.SortableArea;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * What pressing sort turns into: a decision, and then either a line of text or a
 * plan being carried out.
 *
 * <p>Split out from the game so the whole path — press, decide, click, finish — can
 * be walked in a test. The game side hands over a snapshot of the container and the
 * state of the screen, and gets back either a message to draw or a click to send;
 * nothing here knows what a {@code Slot} is.
 *
 * <p>Clicks always address grid cells of the whole area, whichever press produced
 * them. A strip decision computes its clicks against the strip alone, so they are
 * mapped back onto the area here: a caller that had to remember which press produced
 * which coordinate would get it wrong once.
 */
public final class SortRun {

    /** What the game should do after a press or after a step. */
    public sealed interface Outcome {

        /** Draw this line over the container; the container is not touched. */
        record Notice(SortMessages.Message message) implements Outcome {
        }

        /** Send this click, then ask again once the container has settled. */
        record Send(Click click) implements Outcome {
        }

        /** Every click has been sent. */
        record Finished() implements Outcome {
        }

        /**
         * Nothing to do this tick; ask again on the next one.
         *
         * <p>Distinct from a finished run and from a cancelled one. A pace that waits
         * for the container to settle spends most of its ticks here, and a run that
         * reported those ticks as cancellations would abandon itself on its first
         * click.
         */
        record Idle() implements Outcome {
        }
    }

    /**
     * What a press came to: a line of text, or a run already holding its first step.
     *
     * <p>The run is handed back rather than the first step alone, because a step on
     * its own leaves the caller unable to ask for the second. A press that produced
     * clicks and then lost the run would move a container halfway and stop.
     */
    public sealed interface Start {

        /** The press did nothing; draw this line. */
        record Stopped(SortMessages.Message message) implements Start {
        }

        /** The press has clicks to send; ask the run for them. */
        record Started(SortRun run, Outcome first) implements Start {
        }
    }

    private final ClickSession session;
    private final ClickPace pace;

    private SortRun(ClickSession session, ClickPace pace) {
        this.session = session;
        this.pace = pace;
    }

    /** How fast this run's clicks go out. */
    public ClickPace pace() {
        return pace;
    }

    /**
     * Decides what a press does.
     *
     * @param cells          the sortable area's contents in grid order
     * @param area           the area the player asked to sort
     * @param hoveredCell    the cell under the pointer, or a negative number for none
     * @param wholeContainer whether the press asks for the whole container
     * @param settings       the player's layout configuration
     * @param maxStackSizeOf how many of a stack kind fit in one cell
     * @param containerId    the menu the clicks belong to
     * @param cursorBusy     whether the player is already carrying a stack
     */
    public static Start press(List<SlotTarget.SlotState> cells, SortableArea area,
            int hoveredCell, boolean wholeContainer, LayoutSettings settings,
            ToIntFunction<StackKey> maxStackSizeOf, int containerId, boolean cursorBusy,
            ClickPace pace) {
        if (cursorBusy) {
            return stopped("bento-sort.notice.cursor-busy");
        }
        if (wholeContainer) {
            SortDecision decision =
                    SortDecision.wholeContainer(cells, area.grid().shape(), settings, maxStackSizeOf);
            return carryOut(decision, Optional.empty(), containerId, pace);
        }
        Optional<Region> strip = stripAt(area, hoveredCell, settings);
        if (strip.isEmpty()) {
            return stopped("bento-sort.notice.no-strip");
        }
        SortDecision decision = SortDecision.singleRegion(cells, strip.get(), settings, maxStackSizeOf);
        return carryOut(decision, strip, containerId, pace);
    }

    /**
     * Turns a decision into either a notice or a run.
     *
     * @param strip the strip a strip press confined itself to, so its clicks can be
     *              mapped back onto the area; empty for a whole-container press
     */
    private static Start carryOut(SortDecision decision, Optional<Region> strip, int containerId,
            ClickPace pace) {
        Optional<SortMessages.Message> message = SortMessages.forDecision(decision);
        if (message.isPresent()) {
            return new Start.Stopped(message.get());
        }
        List<Click> clicks = toAreaClicks(((SortDecision.Clicks) decision).clicks(), strip);
        SortRun run = new SortRun(ClickSession.of(containerId, clicks), pace);
        return new Start.Started(run, run.step(containerId, true, true));
    }

    /** Rewrites clicks addressed at a strip's own cells as clicks at the area's cells. */
    private static List<Click> toAreaClicks(List<Click> clicks, Optional<Region> strip) {
        if (strip.isEmpty()) {
            return clicks;
        }
        List<Integer> cellIndices = strip.get().cellIndices();
        List<Click> mapped = new ArrayList<>(clicks.size());
        for (Click click : clicks) {
            mapped.add(new Click(cellIndices.get(click.cell()), click.button()));
        }
        return mapped;
    }

    /** Asks a running sort for its next step. */
    public Outcome step(int containerId, boolean screenOpen, boolean settled) {
        // An instant run does not wait to be told the container caught up: the client
        // already applied every click to its own copy of the menu as it sent it, so
        // the sequence it is walking is the one the server will walk too.
        boolean caughtUp = pace == ClickPace.INSTANT || settled;
        ClickSession.Step step = session.advance(containerId, screenOpen, caughtUp);
        if (step instanceof ClickSession.Step.Send send) {
            return new Outcome.Send(send.click());
        }
        if (step instanceof ClickSession.Step.Done) {
            return new Outcome.Finished();
        }
        if (step instanceof ClickSession.Step.Wait) {
            return new Outcome.Idle();
        }
        return new Outcome.Notice(new SortMessages.Message("bento-sort.notice.cancelled"));
    }

    /**
     * The strip a cell of the area sits in.
     *
     * <p>The strip is read from the layout the settings cut, not from the default
     * cut. With a one-cell leftover column the two disagree about which cells form
     * a strip, and sorting a strip the player did not point at is worse than saying
     * nothing.
     */
    public static Optional<Region> stripAt(SortableArea area, int cell,
            LayoutSettings settings) {
        if (cell < 0) {
            return Optional.empty();
        }
        return settings.layoutOf(area.grid().shape()).regionContaining(cell);
    }

    private static Start stopped(String key) {
        return new Start.Stopped(new SortMessages.Message(key));
    }
}
