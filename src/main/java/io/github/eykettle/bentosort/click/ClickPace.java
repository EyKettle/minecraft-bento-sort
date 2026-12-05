package io.github.eykettle.bentosort.click;

/**
 * How fast a plan's clicks go out.
 *
 * <p>{@link #INSTANT} sends every click of a plan in one tick. That is what the
 * server accepts: a click packet is applied in order and is never rejected for
 * arriving with a stale state id — a stale one only makes the server answer with a
 * full state broadcast instead of a partial update. Other sorting mods send a whole
 * plan this way, which is why they look instant.
 *
 * <p>{@link #PACED} sends one click per tick. It buys nothing in correctness that
 * {@link #INSTANT} does not already have: the client applies each click to its own
 * menu as it sends it, so both sides walk the same sequence either way. What it
 * spreads out is the packets, which is the only thing a server that dislikes bursts
 * can object to. It is offered rather than chosen, because making everyone pay
 * latency for a server nobody has named is a guess about someone else's machine.
 */
public enum ClickPace {

    /** Every click of a plan goes out in the same tick. */
    INSTANT,

    /** One click per tick, for a server that dislikes a burst. */
    PACED
}
