package io.github.eykettle.bentosort.client;

import io.github.eykettle.bentosort.plan.SortMessages;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Draws a short line of text over the container panel and lets it fade.
 *
 * <p>The line is drawn into the container screen's own foreground, which is the
 * only place a container can say anything: the HUD — chat and the action bar under
 * it — is drawn before the screen and covered by it, so a message sent there is
 * hidden exactly when the player needs to read it.
 *
 * <p>Above the panel it can still be covered by the tooltip and by the stack on the
 * cursor. That is the order the game draws in, and it is the order that matters: the
 * player's own item is never hidden behind a mod's remark.
 */
final class Notice {

    /** How long a line stays up, in milliseconds. */
    private static final long LIFETIME_MS = 3000L;

    /** The box's padding around the text, in pixels. */
    private static final int PADDING = 4;

    /** Margin between the panel's top edge and the box, in pixels. */
    private static final int MARGIN = 6;

    private static final int BACKDROP = 0xD0000000;
    private static final int TEXT = 0xFFFFFFFF;

    private SortMessages.Message message;
    private long shownAt;

    /** Replaces whatever is up with this line. */
    void show(SortMessages.Message next) {
        this.message = next;
        this.shownAt = System.currentTimeMillis();
    }

    /** Whether a line is up and still within its lifetime. */
    boolean isUp() {
        return message != null && System.currentTimeMillis() - shownAt < LIFETIME_MS;
    }

    /** Forgets the line, for a screen that has gone. */
    void clear() {
        message = null;
    }

    /**
     * Draws the line centred on the panel, just under its top edge.
     *
     * @param leftPos the panel's drawn left edge, in gui-scaled pixels
     * @param topPos  the panel's drawn top edge, in gui-scaled pixels
     * @param width   the panel's drawn width, in gui-scaled pixels
     */
    void draw(GuiGraphicsExtractor graphics, Font font, int leftPos, int topPos, int width) {
        if (!isUp()) {
            return;
        }
        Component text = Component.translatable(message.key(), message.arguments());
        int boxWidth = font.width(text) + PADDING * 2;
        int boxHeight = font.lineHeight + PADDING * 2;
        int x = leftPos + (width - boxWidth) / 2;
        int y = topPos - boxHeight - MARGIN;
        graphics.fill(x, y, x + boxWidth, y + boxHeight, BACKDROP);
        graphics.centeredText(font, text, leftPos + width / 2, y + PADDING, TEXT);
    }
}
