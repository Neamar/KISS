package fr.neamar.kiss.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure helpers for widget line arithmetic.
 *
 * Widgets in minimalistic mode are sized as an integral number of "lines"
 * (see {@code Widgets#getLineHeight()}). These helpers are unit-testable on
 * the JVM and hold no Android framework dependencies.
 */
public final class WidgetUtils {
    /**
     * A launcher cell, used by {@link android.appwidget.AppWidgetProviderInfo#targetCellHeight}, is about two KISS lines tall
     */
    private static final int LINES_PER_TARGET_CELL = 2;

    private WidgetUtils() {
    }

    /**
     * Convert a pixel height into a number of layout lines, rounding up.
     *
     * @param heightPx     height in pixels
     * @param lineHeightPx height of a single line in pixels
     * @return number of lines, always at least 1
     */
    public static int getLineSize(int heightPx, float lineHeightPx) {
        return Math.max(1, (int) Math.ceil(heightPx / lineHeightPx));
    }

    /**
     * Effective minimum height of a widget, snapped to whole lines.
     *
     * @param minHeightPx          {@link android.appwidget.AppWidgetProviderInfo#minHeight}
     * @param targetCellHeightCells {@link android.appwidget.AppWidgetProviderInfo#targetCellHeight} (0 if unsupported), in launcher cells
     * @param lineHeightPx         height of a single line in pixels
     * @return minimum height in pixels
     */
    public static int getMinHeight(int minHeightPx, int targetCellHeightCells, float lineHeightPx) {
        if (targetCellHeightCells > 0) {
            return (int) (targetCellHeightCells * LINES_PER_TARGET_CELL * lineHeightPx);
        } else if (minHeightPx == 0) {
            return 0;
        } else {
            return (int) (getLineSize(minHeightPx, lineHeightPx) * lineHeightPx);
        }
    }

    /**
     * Width a new widget starts with, in columns.
     *
     * @param minWidthPx            {@link android.appwidget.AppWidgetProviderInfo#minWidth}
     * @param targetCellWidthCells  {@link android.appwidget.AppWidgetProviderInfo#targetCellWidth} (0 if unsupported)
     * @param columnWidthPx         width of a grid column, 0 if unknown yet
     * @param columns               number of columns in the grid
     */
    public static int getInitialWidth(int minWidthPx, int targetCellWidthCells, float columnWidthPx, int columns) {
        int width;
        if (targetCellWidthCells > 0) {
            width = targetCellWidthCells;
        } else if (columnWidthPx > 0) {
            width = getLineSize(minWidthPx, columnWidthPx);
        } else {
            width = columns;
        }
        return Math.max(1, Math.min(columns, width));
    }

    /**
     * Position of a widget in the grid, in cells
     */
    public static final class Cell {
        public final int id;
        public int x, y, w, h;

        public Cell(int id, int x, int y, int w, int h) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean overlaps(Cell o) {
            return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }

        @Override
        public String toString() {
            return id + "-" + x + "-" + y + "-" + w + "-" + h;
        }
    }

    /**
     * Parse widgets preference: "id-x-y-w-h" entries separated by ";".
     * Legacy "id-lines" entries (full width stack) are placed below each other.
     */
    public static List<Cell> parseCells(String pref, int columns) {
        // far beyond any real layout, keeps pixel positions from overflowing
        final int maxRows = 1000;
        List<Cell> cells = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        int nextY = 0;
        for (String entry : pref.split(";")) {
            String[] conf = entry.split("-");
            try {
                Cell cell;
                if (conf.length == 2) {
                    cell = new Cell(Integer.parseInt(conf[0]), 0, nextY, columns, Integer.parseInt(conf[1]));
                } else if (conf.length == 5) {
                    cell = new Cell(Integer.parseInt(conf[0]), Integer.parseInt(conf[1]), Integer.parseInt(conf[2]), Integer.parseInt(conf[3]), Integer.parseInt(conf[4]));
                } else {
                    continue;
                }
                // keep stored values inside the grid
                cell.w = Math.max(1, Math.min(columns, cell.w));
                cell.x = Math.max(0, Math.min(columns - cell.w, cell.x));
                cell.y = Math.max(0, Math.min(maxRows, cell.y));
                cell.h = Math.max(1, Math.min(maxRows, cell.h));
                if (ids.add(cell.id)) {
                    nextY = Math.max(nextY, cell.y + cell.h);
                    cells.add(cell);
                }
            } catch (NumberFormatException e) {
                // skip corrupted entry
            }
        }
        if (!cells.isEmpty()) {
            // resolve overlapping entries
            pushDown(cells, cells.get(0));
        }
        return cells;
    }

    /**
     * Push down every cell overlapping {@code moved} (and those they then overlap),
     * so no cell overlaps another. Cells only ever move down, keeping their order.
     */
    public static void pushDown(List<Cell> cells, Cell moved) {
        List<Cell> others = new ArrayList<>(cells);
        others.remove(moved);
        Collections.sort(others, (a, b) -> a.y != b.y ? Integer.compare(a.y, b.y) : Integer.compare(a.x, b.x));
        List<Cell> placed = new ArrayList<>();
        placed.add(moved);
        for (Cell cell : others) {
            boolean pushed;
            do {
                pushed = false;
                for (Cell p : placed) {
                    if (cell.overlaps(p)) {
                        cell.y = p.y + p.h;
                        pushed = true;
                    }
                }
            } while (pushed);
            placed.add(cell);
        }
    }
}
