package fr.neamar.kiss.ui;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

class DrawStallDetectorTest {
    private final DrawStallDetector detector = new DrawStallDetector();

    private void skipDraws(int count) {
        for (int i = 0; i < count; i++) {
            detector.onPreDraw();
        }
    }

    @Test
    void drawnWindowIsNotStalled() {
        for (int i = 0; i < 100; i++) {
            detector.onPreDraw();
            detector.onDraw();
        }
        assertThat(detector.isStalled(), is(false));
    }

    @Test
    void idleWindowIsNotStalled() {
        assertThat(detector.isStalled(), is(false));
    }

    @Test
    void toleratesDrawsSkippedByAnimations() {
        // e.g. AnimatedListView skips one draw for each change
        for (int i = 0; i < 100; i++) {
            skipDraws(2);
            detector.onDraw();
        }
        assertThat(detector.isStalled(), is(false));
    }

    @Test
    void neverDrawnWindowIsStalled() {
        skipDraws(DrawStallDetector.MAX_SKIPPED_DRAWS);
        assertThat(detector.isStalled(), is(false));
        skipDraws(1);
        assertThat(detector.isStalled(), is(true));
    }

    @Test
    void drawingAgainEndsTheStall() {
        skipDraws(10);
        detector.onDraw();
        assertThat(detector.isStalled(), is(false));
    }

    @Test
    void resetForgetsSkippedDraws() {
        skipDraws(10);
        detector.reset();
        assertThat(detector.isStalled(), is(false));
    }
}
