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

    @Test
    void initialWidthFromTargetCellWidth() {
        assertThat(WidgetUtils.getInitialWidth(10, 2, 8), equalTo(4));
    }

    @Test
    void initialWidthFromTargetCellWidthIsClampedToGrid() {
        assertThat(WidgetUtils.getInitialWidth(10, 5, 8), equalTo(8));
    }

    @Test
    void initialWidthFromMinWidthUsesDesignGuidelines() {
        // minWidth = 70 * cells - 30
        assertThat(WidgetUtils.getInitialWidth(250, 0, 8), equalTo(8));
        assertThat(WidgetUtils.getInitialWidth(251, 0, 8), equalTo(8));
        assertThat(WidgetUtils.getInitialWidth(180, 0, 8), equalTo(6));
    }

    @Test
    void minHeightFromOneTargetCellIsTwoLines() {
        assertThat(WidgetUtils.getMinHeight(0, 1, LINE_HEIGHT_PX), equalTo(300));
    }

    @Test
    void parseEmptyPref() {
        assertThat(WidgetUtils.parseCells("", 4).size(), equalTo(0));
    }

    @Test
    void parseLegacyAfterGridEntryGoesBelowIt() {
        List<WidgetUtils.Cell> cells = WidgetUtils.parseCells("1-0-0-2-2;2-3", 4);
        assertThat(cells.toString(), equalTo("[1-0-0-2-2, 2-0-2-4-3]"));
    }

    @Test
    void parseRoundTrip() {
        String pref = "1-0-0-3-3;2-3-0-1-2;3-0-3-4-1;4-1-6-2-2";
        List<WidgetUtils.Cell> cells = WidgetUtils.parseCells(pref, 4);
        StringBuilder serialized = new StringBuilder();
        for (WidgetUtils.Cell cell : cells) {
            serialized.append(serialized.length() == 0 ? "" : ";").append(cell);
        }
        assertThat(serialized.toString(), equalTo(pref));
    }

    @Test
    void pushDownMovesWidgetAboveBelowMovedOne() {
        // moving a widget up onto another sends the other one below it
        WidgetUtils.Cell top = new WidgetUtils.Cell(1, 0, 0, 4, 2);
        WidgetUtils.Cell moved = new WidgetUtils.Cell(2, 0, 1, 4, 2);
        List<WidgetUtils.Cell> cells = new ArrayList<>(Arrays.asList(top, moved));
        WidgetUtils.pushDown(cells, moved);
        assertThat(cells.toString(), equalTo("[1-0-3-4-2, 2-0-1-4-2]"));
    }

    @Test
    void pushDownLeavesSideBySideWidgetsAlone() {
        WidgetUtils.Cell left = new WidgetUtils.Cell(1, 0, 0, 3, 3);
        WidgetUtils.Cell right = new WidgetUtils.Cell(2, 3, 0, 1, 2);
        List<WidgetUtils.Cell> cells = new ArrayList<>(Arrays.asList(left, right));
        WidgetUtils.pushDown(cells, left);
        assertThat(cells.toString(), equalTo("[1-0-0-3-3, 2-3-0-1-2]"));
    }

    @Test
    void pushDownNeverOverlapsNorMovesUp() {
        java.util.Random random = new java.util.Random(42);
        for (int run = 0; run < 1000; run++) {
            List<WidgetUtils.Cell> cells = new ArrayList<>();
            int count = 1 + random.nextInt(8);
            for (int i = 0; i < count; i++) {
                int w = 1 + random.nextInt(4);
                cells.add(new WidgetUtils.Cell(i, random.nextInt(5 - w), random.nextInt(10), w, 1 + random.nextInt(4)));
            }
            int[] before = new int[count];
            for (int i = 0; i < count; i++) {
                before[i] = cells.get(i).y;
            }
            WidgetUtils.Cell moved = cells.get(random.nextInt(count));
            int movedY = moved.y;
            WidgetUtils.pushDown(cells, moved);

            assertThat(moved.y, equalTo(movedY));
            for (int i = 0; i < count; i++) {
                WidgetUtils.Cell a = cells.get(i);
                assertThat("cell moved up in run " + run, a.y >= before[i], equalTo(true));
                for (int j = i + 1; j < count; j++) {
                    WidgetUtils.Cell b = cells.get(j);
                    boolean overlap = a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;
                    assertThat("overlap in run " + run + ": " + cells, overlap, equalTo(false));
                }
            }
        }
    }

    @Test
    void initialWidthGuidelinesTable() {
        // widgets designed for 1 to 4 launcher cells take 2 to 8 grid columns
        assertThat(WidgetUtils.getInitialWidth(40, 0, 8), equalTo(2));
        assertThat(WidgetUtils.getInitialWidth(110, 0, 8), equalTo(4));
        assertThat(WidgetUtils.getInitialWidth(180, 0, 8), equalTo(6));
        assertThat(WidgetUtils.getInitialWidth(250, 0, 8), equalTo(8));
    }

    @Test
    void initialWidthWithoutMinWidthIsOneLauncherCell() {
        assertThat(WidgetUtils.getInitialWidth(0, 0, 8), equalTo(2));
    }

    @Test
    void initialWidthOfHugeWidgetIsFullWidth() {
        assertThat(WidgetUtils.getInitialWidth(5000, 0, 8), equalTo(8));
    }

    @Test
    void targetCellIsSquareBlockOfGridCells() {
        // a 2x2 widget gets as many columns as lines
        int lines = WidgetUtils.getLineSize(WidgetUtils.getMinHeight(0, 2, LINE_HEIGHT_PX), LINE_HEIGHT_PX);
        assertThat(WidgetUtils.getInitialWidth(0, 2, 8), equalTo(lines));
    }

    @Test
    void parseLegacyStackOnEightColumns() {
        assertThat(WidgetUtils.parseCells("12-3", 8).toString(), equalTo("[12-0-0-8-3]"));
    }

    @Test
    void parseClampsXOnEightColumns() {
        assertThat(WidgetUtils.parseCells("1-7-0-3-1", 8).toString(), equalTo("[1-5-0-3-1]"));
    }

    private static final float CELL_PX = 100f;

    @Test
    void clampSizeKeepsSizeWithinLimits() {
        assertThat(WidgetUtils.clampSize(3, 150, 500, CELL_PX, 8), equalTo(3));
    }

    @Test
    void clampSizeRoundsMinimumUp() {
        // 150px need 2 cells
        assertThat(WidgetUtils.clampSize(1, 150, 0, CELL_PX, 8), equalTo(2));
    }

    @Test
    void clampSizeAppliesMaximum() {
        assertThat(WidgetUtils.clampSize(7, 0, 300, CELL_PX, 8), equalTo(3));
    }

    @Test
    void clampSizeWithoutMaximumIsLimitedByGrid() {
        assertThat(WidgetUtils.clampSize(20, 0, 0, CELL_PX, 8), equalTo(8));
    }

    @Test
    void clampSizeMaximumBelowMinimumUsesMinimum() {
        assertThat(WidgetUtils.clampSize(1, 400, 200, CELL_PX, 8), equalTo(4));
    }

    @Test
    void clampSizeGridEdgeWinsOverMinimum() {
        // a widget at the right edge can't grow beyond the grid, even below its minimum
        assertThat(WidgetUtils.clampSize(1, 400, 0, CELL_PX, 2), equalTo(2));
    }

    @Test
    void clampSizeNeverBelowOneCell() {
        assertThat(WidgetUtils.clampSize(-3, 0, 0, CELL_PX, 8), equalTo(1));
    }

    @Test
    void parseKeepsWidgetWithCorruptedPosition() {
        // the id is kept so the widget isn't deleted as a zombie
        assertThat(WidgetUtils.parseCells("1-0-0-8-2;12-abc;7-1-2-3;8--1-0-1-2", 8).toString(),
                equalTo("[1-0-0-8-2, 12-0-2-8-2, 7-0-4-8-2, 8-0-6-8-2]"));
    }

    @Test
    void parseSkipsEntryWithoutId() {
        assertThat(WidgetUtils.parseCells("abc-0-0-1-1;-1;2-3", 8).toString(), equalTo("[2-0-0-8-3]"));
    }

    @Test
    void parseCapsHugeLegacyEntry() {
        assertThat(WidgetUtils.parseCells("4-99999999", 8).toString(), equalTo("[4-0-0-8-1000]"));
    }

    @Test
    void parseSkipsSeparatorOnlyEntries() {
        assertThat(WidgetUtils.parseCells("-;--;9-0-0-4-4", 8).toString(), equalTo("[9-0-0-4-4]"));
    }
}
