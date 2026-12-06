package io.github.eykettle.bentosort.plan;

/**
 * What started a sort, which decides what the player is owed when it cannot happen.
 *
 * <p>There are three reasons a container gets sorted and they answer differently when
 * there is nothing to do.
 *
 * <p>A key press is a request: the player asked, so a refusal or a tidy container is
 * worth a line of text, or they cannot tell a working mod from a broken one.
 *
 * <p>Opening a container is not a request. The player asked for the container to be
 * sorted, not for a report on it; saying "already arranged" on every chest would turn a
 * setting into a lecture.
 *
 * <p>A transfer is neither. It is a consequence of something the player did, and the
 * thing they did already has its own visible outcome — the stack moved. Words about the
 * sort that followed would arrive attached to an action that succeeded, and a player
 * moving a stack in and out would read the same sentence on every click.
 *
 * <p>The three are not a flag because the three reasons are not a spectrum: one of them
 * speaks, and a fourth reason added later would have to answer the question again rather
 * than pick a boolean.
 */
public enum SortTrigger {

    /** The player pressed a key over a container. */
    PRESS(true),

    /** A container finished opening and the player asked for it to be sorted. */
    OPEN(false),

    /** A stack arrived in the container and the sort is putting it in its region. */
    TRANSFER(false);

    private final boolean answers;

    SortTrigger(boolean answers) {
        this.answers = answers;
    }

    /** Whether a run that cannot proceed owes the player a line of text. */
    public boolean answers() {
        return answers;
    }
}
