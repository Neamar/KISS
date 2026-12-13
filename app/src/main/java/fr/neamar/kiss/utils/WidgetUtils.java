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
     * A launcher cell, used by {@link android.appwidget.AppWidgetProviderInfo#targetCellWidth} and
     * {@link android.appwidget.AppWidgetProviderInfo#targetCellHeight}, is about two KISS grid cells wide and tall
     */
    private static final int CELLS_PER_LAUNCHER_CELL = 2;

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
            return (int) (targetCellHeightCells * CELLS_PER_LAUNCHER_CELL * lineHeightPx);
        } else if (minHeightPx == 0) {
            return 0;
        } else {
            return (int) (getLineSize(minHeightPx, lineHeightPx) * lineHeightPx);
        }
    }

    /**
     * Clamp a size in cells to the widget limits given in pixels
     *
     * @param cells    requested size, in cells
     * @param minPx    minimum widget size
     * @param maxPx    maximum widget size, 0 if unlimited
     * @param cellPx   size of a cell
     * @param maxCells cells available in the grid
     */
    public static int clampSize(int cells, int minPx, int maxPx, float cellPx, int maxCells) {
        int min = getLineSize(minPx, cellPx);
        int max = maxPx > 0 ? Math.max(min, getLineSize(maxPx, cellPx)) : Integer.MAX_VALUE;
        return Math.max(1, Math.min(maxCells, Math.max(min, Math.min(max, cells))));
    }

    /**
     * Width a new widget starts with, in columns.
     *
     * @param minWidthDp           {@link android.appwidget.AppWidgetProviderInfo#minWidth}, in dp
     * @param targetCellWidthCells {@link android.appwidget.AppWidgetProviderInfo#targetCellWidth} (0 if unsupported), in launcher cells
     * @param columns              number of columns in the grid
     */
    public static int getInitialWidth(int minWidthDp, int targetCellWidthCells, int columns) {
        // minWidth is a minimum: get the launcher cells it was designed for with the
        // widget design guidelines formula, minWidth = 70 * cells - 30
        int launcherCells = targetCellWidthCells > 0 ? targetCellWidthCells : (int) Math.ceil((minWidthDp + 30) / 70.0);
        return Math.max(1, Math.min(columns, launcherCells * CELLS_PER_LAUNCHER_CELL));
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
            int id;
            try {
                // "-" splits into no fields at all
                id = Integer.parseInt(conf.length > 0 ? conf[0] : "");
            } catch (NumberFormatException e) {
                // no widget to keep
                continue;
            }
            Cell cell;
            try {
                if (conf.length == 2) {
                    cell = new Cell(id, 0, nextY, columns, Integer.parseInt(conf[1]));
                } else if (conf.length == 5) {
                    cell = new Cell(id, Integer.parseInt(conf[1]), Integer.parseInt(conf[2]), Integer.parseInt(conf[3]), Integer.parseInt(conf[4]));
                } else {
                    throw new NumberFormatException(entry);
                }
            } catch (NumberFormatException e) {
                // corrupted position: keep the widget, as unlisted widgets get deleted
                cell = new Cell(id, 0, nextY, columns, 2);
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
