package fr.neamar.kiss.ui;

/**
 * Detects a window that keeps being laid out, but is never drawn.
 * <p>
 * Every pass on the view tree is announced by a "pre draw" event, normally followed by a "draw" event.
 * A single pass may legitimately be skipped (a pre draw listener can ask for it), several in a row can't.
 */
public class DrawStallDetector {
    /**
     * Number of consecutive passes without drawing before the window is considered stalled
     */
    static final int MAX_SKIPPED_DRAWS = 4;

    private int skippedDraws = 0;

    /**
     * A pass is about to draw. It counts as skipped until {@link #onDraw()} is called.
     */
    public void onPreDraw() {
        skippedDraws++;
    }

    /**
     * The window is being drawn
     */
    public void onDraw() {
        skippedDraws = 0;
    }

    /**
     * Forget about earlier passes, e.g. when the window was legitimately not drawn in the meantime
     */
    public void reset() {
        skippedDraws = 0;
    }

    public boolean isStalled() {
        // The last pass may still be about to draw
        return skippedDraws > MAX_SKIPPED_DRAWS;
    }
}
