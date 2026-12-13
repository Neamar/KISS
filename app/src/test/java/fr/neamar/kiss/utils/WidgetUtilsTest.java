package fr.neamar.kiss.utils;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Unit tests for widget sizing helpers.
 *
 * Widgets are laid out in "lines" of a fixed pixel height
 * ({@code Widgets#getLineHeight()}); these tests verify the pure
 * line-arithmetic used to size newly added widgets.
 */
class WidgetUtilsTest {
    private static final float LINE_HEIGHT_PX = 150f; // 50dp @ 3x density

    @Test
    void zeroHeightSnapsToOneLine() {
        assertThat(WidgetUtils.getLineSize(0, LINE_HEIGHT_PX), equalTo(1));
    }

    @Test
    void partialLineRoundsUp() {
        assertThat(WidgetUtils.getLineSize(1, LINE_HEIGHT_PX), equalTo(1));
        assertThat(WidgetUtils.getLineSize(151, LINE_HEIGHT_PX), equalTo(2));
        assertThat(WidgetUtils.getLineSize(299, LINE_HEIGHT_PX), equalTo(2));
    }

    @Test
    void exactMultipleOfLineHeight() {
        assertThat(WidgetUtils.getLineSize(300, LINE_HEIGHT_PX), equalTo(2));
        assertThat(WidgetUtils.getLineSize(600, LINE_HEIGHT_PX), equalTo(4));
    }

    @Test
    void minHeightFromTargetCellHeight() {
        // API S+ widgets declare their preferred size in launcher cells, two lines each
        assertThat(WidgetUtils.getMinHeight(1000, 3, LINE_HEIGHT_PX), equalTo(900));
    }

    @Test
    void minHeightZeroStaysZero() {
        assertThat(WidgetUtils.getMinHeight(0, 0, LINE_HEIGHT_PX), equalTo(0));
    }

    @Test
    void minHeightSnapsToWholeLines() {
        // minHeight of 1.4 lines snaps to 2 lines
        assertThat(WidgetUtils.getMinHeight(210, 0, LINE_HEIGHT_PX), equalTo(300));
    }

    @Test
    void parseLegacyStackAsFullWidth() {
        List<WidgetUtils.Cell> cells = WidgetUtils.parseCells("12-3;7-2", 4);
        assertThat(cells.toString(), equalTo("[12-0-0-4-3, 7-0-3-4-2]"));
    }

    @Test
    void parseGridAndSkipCorruptEntries() {
        // out of grid values are clamped, garbage is skipped
        List<WidgetUtils.Cell> cells = WidgetUtils.parseCells("1-3-0-2-1;;x-y;2-0-5-9-0", 4);
        assertThat(cells.toString(), equalTo("[1-2-0-2-1, 2-0-5-4-1]"));
    }

    @Test
    void pushDownCascades() {
        WidgetUtils.Cell a = new WidgetUtils.Cell(1, 0, 0, 4, 2);
        WidgetUtils.Cell b = new WidgetUtils.Cell(2, 0, 2, 2, 1);
        WidgetUtils.Cell c = new WidgetUtils.Cell(3, 0, 3, 4, 1);
        WidgetUtils.Cell side = new WidgetUtils.Cell(4, 3, 2, 1, 1);
        List<WidgetUtils.Cell> cells = new ArrayList<>(Arrays.asList(a, b, c, side));
        // a grows by one row: b is pushed into c, which is pushed too; side is pushed below a
        a.h = 3;
        WidgetUtils.pushDown(cells, a);
        assertThat(cells.toString(), equalTo("[1-0-0-4-3, 2-0-3-2-1, 3-0-4-4-1, 4-3-3-1-1]"));
    }

    @Test
    void pushDownKeepsGaps() {
        WidgetUtils.Cell a = new WidgetUtils.Cell(1, 1, 5, 2, 2);
        WidgetUtils.Cell b = new WidgetUtils.Cell(2, 0, 0, 1, 1);
        List<WidgetUtils.Cell> cells = new ArrayList<>(Arrays.asList(a, b));
        WidgetUtils.pushDown(cells, a);
        assertThat(cells.toString(), equalTo("[1-1-5-2-2, 2-0-0-1-1]"));
    }

    @Test
    void parseResolvesOverlaps() {
        List<WidgetUtils.Cell> cells = WidgetUtils.parseCells("1-0-0-2-2;2-1-1-2-2;3-0-0-4-1", 4);
        assertThat(cells.toString(), equalTo("[1-0-0-2-2, 2-1-3-2-2, 3-0-2-4-1]"));
    }

    @Test
    void parseBoundsHugeValuesAndSkipsDuplicates() {
        List<WidgetUtils.Cell> cells = WidgetUtils.parseCells("5-0-2147483647-4-99999;5-0-0-1-1", 4);
        assertThat(cells.toString(), equalTo("[5-0-1000-4-1000]"));
    }
}
