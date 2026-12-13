package fr.neamar.kiss.ui;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import fr.neamar.kiss.UIColors;
import fr.neamar.kiss.utils.DrawableUtils;
import fr.neamar.kiss.utils.WidgetUtils;
import fr.neamar.kiss.utils.WidgetUtils.Cell;

/**
 * Lays widgets out on a grid of {@link #COLUMNS} columns and unlimited rows.
 * Long-press then move drags a widget, {@link #startResize(View)} shows a resize handle.
 * Widgets overlapping a moved or resized widget are pushed down.
 */
public class WidgetGrid extends ViewGroup {
    public static final int COLUMNS = 4;

    public interface Listener {
        void onDragStarted();

        void onLayoutEdited();
    }

    public static class LayoutParams extends ViewGroup.LayoutParams {
        public final Cell cell;
        /**
         * Size limits declared by the widget, in pixels; a max of 0 means unlimited
         */
        final int minWidth, minHeight, maxWidth, maxHeight;
        /**
         * {@link AppWidgetProviderInfo#resizeMode}
         */
        final int resizeMode;

        public LayoutParams(Cell cell, int minWidth, int minHeight, int maxWidth, int maxHeight, int resizeMode) {
            super(MATCH_PARENT, MATCH_PARENT);
            this.cell = cell;
            this.minWidth = minWidth;
            this.minHeight = minHeight;
            this.maxWidth = maxWidth;
            this.maxHeight = maxHeight;
            this.resizeMode = resizeMode;
        }
    }

    private final int rowHeight;
    private final int touchSlop;
    private final int handleRadius;
    private float cellWidth;
    private Listener listener;

    /**
     * Rows added below the widgets while dragging, to be able to drop there
     */
    private int extraRows;
    /**
     * Cells of all children when the current drag or resize started
     */
    private List<Cell> snapshot;

    // drag state
    private View armed;
    private View dragged;
    private int targetX, targetY;
    private float downRawX = Float.NaN, downRawY, lastRawX, lastRawY;
    private int downScrollY, scrollDirection;
    /**
     * Lowest row a widget can be dropped on: right below all others, so it can't end out of reach
     */
    private int maxDropRow;
    private final Runnable autoScroller = this::autoScrollStep;

    // resize state
    private View resizing;
    private boolean resizeInProgress;
    /**
     * A touch outside the handle ends resize mode, unless it becomes a two-finger scroll
     */
    private boolean stopResizeOnUp;
    /**
     * Distance between the finger and the bottom right corner of the widget being resized
     */
    private float handleOffsetX, handleOffsetY;

    public WidgetGrid(Context context, AttributeSet attrs) {
        super(context, attrs);
        // rounded like the framework rounds widget sizes, so a 50dp widget fits in one row
        rowHeight = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 50, getResources().getDisplayMetrics()));
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        handleRadius = DrawableUtils.dpToPx(context, 8);
    }

    public int getRowHeight() {
        return rowHeight;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * @return number of rows used by widgets
     */
    public int getRowCount() {
        int rows = 0;
        for (int i = 0; i < getChildCount(); i++) {
            Cell c = cell(getChildAt(i));
            rows = Math.max(rows, c.y + c.h);
        }
        return rows;
    }

    private static Cell cell(View child) {
        return ((LayoutParams) child.getLayoutParams()).cell;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        cellWidth = width / (float) COLUMNS;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Rect r = bounds(cell(child));
            child.measure(MeasureSpec.makeMeasureSpec(r.width(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(r.height(), MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, resolveSize((getRowCount() + extraRows) * rowHeight, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            Rect bounds = bounds(cell(child));
            child.layout(bounds.left, bounds.top, bounds.right, bounds.bottom);
        }
    }

    private Rect bounds(Cell c) {
        return new Rect(Math.round(c.x * cellWidth), c.y * rowHeight, Math.round((c.x + c.w) * cellWidth), (c.y + c.h) * rowHeight);
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p instanceof LayoutParams;
    }

    @Override
    protected ViewGroup.LayoutParams generateDefaultLayoutParams() {
        // a cell can't be guessed: it holds the widget id that gets saved
        throw new IllegalArgumentException("Widgets need a WidgetGrid.LayoutParams");
    }

    @Override
    protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        return generateDefaultLayoutParams();
    }

    /**
     * Snapshot cells of all children, to compute previews from the state the gesture started with
     */
    private void takeSnapshot() {
        snapshot = new ArrayList<>();
        for (int i = 0; i < getChildCount(); i++) {
            Cell c = cell(getChildAt(i));
            snapshot.add(new Cell(c.id, c.x, c.y, c.w, c.h));
        }
    }

    /**
     * Place {@code moving} at the given cell, push down other widgets and animate them to their new cell.
     * The dragged widget keeps its cell until it is dropped.
     */
    private void preview(View moving, int x, int y, int w, int h) {
        if (snapshot == null || snapshot.size() != getChildCount()) {
            return;
        }
        List<Cell> cells = new ArrayList<>();
        Cell moved = null;
        for (int i = 0; i < snapshot.size(); i++) {
            Cell s = snapshot.get(i);
            Cell c = getChildAt(i) == moving ? (moved = new Cell(s.id, x, y, w, h)) : new Cell(s.id, s.x, s.y, s.w, s.h);
            cells.add(c);
        }
        WidgetUtils.pushDown(cells, moved);
        // only animate pushed widgets: a resize animation would send a size update to the widget every frame
        TransitionManager.beginDelayedTransition(this, new ChangeBounds().setDuration(150).excludeTarget(moving, true));
        for (int i = 0; i < cells.size(); i++) {
            View child = getChildAt(i);
            if (child != dragged) {
                Cell c = cell(child), n = cells.get(i);
                c.x = n.x;
                c.y = n.y;
                c.w = n.w;
                c.h = n.h;
            }
        }
        requestLayout();
    }

    /**
     * The given child was long pressed: moving the finger now drags it
     */
    public void armDrag(View child) {
        armed = child;
        downRawX = Float.NaN;
        if (child instanceof WidgetView) {
            // the events between touch down and long press may have gone to the widget content
            downRawX = ((WidgetView) child).downRawX;
            downRawY = ((WidgetView) child).downRawY;
            downScrollY = getScrollParent().getScrollY();
        }
    }

    /**
     * Touch listener of children, receiving the events children intercept after a long press
     */
    public boolean onChildTouch(View child, MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            armed = null;
        }
        if (child != armed) {
            return false;
        }
        if (action == MotionEvent.ACTION_CANCEL && dragged != null) {
            // a cancel can be synthetic, at (0, 0): drop where the last real event was
            drop();
            armed = null;
            return false;
        }
        lastRawX = ev.getRawX();
        lastRawY = ev.getRawY();
        if (Float.isNaN(downRawX)) {
            downRawX = lastRawX;
            downRawY = lastRawY;
            downScrollY = getScrollParent().getScrollY();
        } else if (dragged == null && action == MotionEvent.ACTION_MOVE && Math.hypot(lastRawX - downRawX, lastRawY - downRawY) > touchSlop) {
            startDrag(child);
        }
        if (dragged != null) {
            updateDrag();
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragged != null) {
                drop();
            }
            armed = null;
        }
        return false;
    }

    private void startDrag(View child) {
        stopResize();
        dragged = child;
        Cell c = cell(child);
        targetX = c.x;
        targetY = c.y;
        extraRows = c.h;
        child.bringToFront();
        child.setAlpha(.8f);
        requestDisallowInterceptTouchEvent(true);
        // bringToFront reordered children
        takeSnapshot();
        maxDropRow = 0;
        for (Cell s : snapshot) {
            if (s.id != c.id) {
                maxDropRow = Math.max(maxDropRow, s.y + s.h);
            }
        }
        if (listener != null) {
            listener.onDragStarted();
        }
    }

    private void updateDrag() {
        float dx = lastRawX - downRawX;
        float dy = lastRawY - downRawY + getScrollParent().getScrollY() - downScrollY;
        dragged.setTranslationX(dx);
        dragged.setTranslationY(dy);
        Cell c = cell(dragged);
        int x = Math.max(0, Math.min(COLUMNS - c.w, Math.round(c.x + dx / cellWidth)));
        int y = Math.max(0, Math.min(maxDropRow, Math.round(c.y + dy / rowHeight)));
        if (x != targetX || y != targetY) {
            targetX = x;
            targetY = y;
            preview(dragged, x, y, c.w, c.h);
        }
        autoScroll();
    }

    /**
     * Scroll while the finger is close to the top or bottom edge
     */
    private void autoScroll() {
        View scroll = getScrollParent();
        int[] location = new int[2];
        scroll.getLocationOnScreen(location);
        scrollDirection = lastRawY < location[1] + rowHeight ? -1 : lastRawY > location[1] + scroll.getHeight() - rowHeight ? 1 : 0;
        removeCallbacks(autoScroller);
        if (scrollDirection != 0 && scroll.canScrollVertically(scrollDirection)) {
            postOnAnimation(autoScroller);
        }
    }

    private void autoScrollStep() {
        if (dragged != null) {
            getScrollParent().scrollBy(0, scrollDirection * rowHeight / 6);
            updateDrag();
        }
    }

    private View getScrollParent() {
        return (View) getParent();
    }

    private void drop() {
        removeCallbacks(autoScroller);
        View child = dragged;
        dragged = null;
        snapshot = null;
        extraRows = 0;
        Cell c = cell(child);
        // keep the widget where the finger left it, then animate it into its cell
        Rect from = bounds(c);
        c.x = targetX;
        c.y = targetY;
        Rect to = bounds(c);
        child.setTranslationX(from.left + child.getTranslationX() - to.left);
        child.setTranslationY(from.top + child.getTranslationY() - to.top);
        child.animate().translationX(0).translationY(0).alpha(1).setDuration(150);
        requestLayout();
        if (listener != null) {
            listener.onLayoutEdited();
        }
    }

    /**
     * Display a resize handle on the given child, until the next touch outside of it
     */
    public void startResize(View child) {
        stopResize();
        resizing = child;
        if (child instanceof FrameLayout) {
            ((FrameLayout) child).setForeground(new ResizeFrame(UIColors.getPrimaryColor(getContext())));
        }
        excludeHandleFromSystemGestures(cell(child));
    }

    /**
     * Keep the back gesture from stealing drags of a handle close to the screen edge
     */
    private void excludeHandleFromSystemGestures(@Nullable Cell c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            List<Rect> rects = new ArrayList<>();
            if (c != null) {
                Rect b = bounds(c);
                int size = handleRadius * 4;
                rects.add(new Rect(b.right - size, b.bottom - size, b.right + size, b.bottom + size));
            }
            setSystemGestureExclusionRects(rects);
        }
    }

    /**
     * Abort any drag or resize without saving, e.g. before all widgets are removed:
     * removing views cancels the current touch, which must not be saved as a drop of an empty grid
     */
    public void cancelEdit() {
        removeCallbacks(autoScroller);
        if (dragged != null) {
            dragged.setTranslationX(0);
            dragged.setTranslationY(0);
            dragged.setAlpha(1);
            dragged = null;
        }
        armed = null;
        snapshot = null;
        extraRows = 0;
        stopResize();
    }

    /**
     * @return true if resize mode was active
     */
    public boolean stopResize() {
        if (resizing instanceof FrameLayout) {
            ((FrameLayout) resizing).setForeground(null);
        }
        boolean wasResizing = resizing != null;
        if (wasResizing) {
            excludeHandleFromSystemGestures(null);
        }
        resizing = null;
        resizeInProgress = false;
        stopResizeOnUp = false;
        return wasResizing;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (resizing != null && resizing.getParent() != this) {
            stopResize();
        }
        // while resizing, touches are for the handle only
        return resizing != null;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (resizing == null) {
            return false;
        }
        Cell c = cell(resizing);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (Math.hypot(ev.getX() - resizing.getRight(), ev.getY() - resizing.getBottom()) > handleRadius * 4) {
                    stopResizeOnUp = true;
                    return true;
                }
                resizeInProgress = true;
                takeSnapshot();
                handleOffsetX = ev.getX() - resizing.getRight();
                handleOffsetY = ev.getY() - resizing.getBottom();
                requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_MOVE:
                if (resizeInProgress) {
                    LayoutParams lp = (LayoutParams) resizing.getLayoutParams();
                    int w = clamp(Math.round((ev.getX() - handleOffsetX) / cellWidth - c.x), lp.minWidth, lp.maxWidth, cellWidth, COLUMNS - c.x);
                    int h = clamp(Math.round((ev.getY() - handleOffsetY) / rowHeight - c.y), lp.minHeight, lp.maxHeight, rowHeight, Integer.MAX_VALUE);
                    if ((lp.resizeMode & AppWidgetProviderInfo.RESIZE_HORIZONTAL) == 0) {
                        w = c.w;
                    }
                    if ((lp.resizeMode & AppWidgetProviderInfo.RESIZE_VERTICAL) == 0) {
                        h = c.h;
                    }
                    if (w != c.w || h != c.h) {
                        preview(resizing, c.x, c.y, w, h);
                        excludeHandleFromSystemGestures(c);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (resizeInProgress && listener != null) {
                    listener.onLayoutEdited();
                }
                resizeInProgress = false;
                snapshot = null;
                // a scroll cancels the gesture: stay in resize mode
                if (stopResizeOnUp && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                    stopResize();
                }
                stopResizeOnUp = false;
                break;
        }
        return true;
    }

    /**
     * Clamp a size in cells to the widget limits given in pixels
     */
    private static int clamp(int cells, int minPx, int maxPx, float cellPx, int maxCells) {
        int min = WidgetUtils.getLineSize(minPx, cellPx);
        int max = maxPx > 0 ? Math.max(min, WidgetUtils.getLineSize(maxPx, cellPx)) : Integer.MAX_VALUE;
        return Math.max(1, Math.min(maxCells, Math.max(min, Math.min(max, cells))));
    }

    /**
     * Frame around the widget being resized, with a handle in its bottom right corner
     */
    private class ResizeFrame extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ResizeFrame(int color) {
            paint.setColor(color);
            paint.setStrokeWidth(handleRadius / 3f);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect b = getBounds();
            float inset = paint.getStrokeWidth() / 2;
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawRect(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(b.right - handleRadius * 2, b.bottom - handleRadius * 2, handleRadius, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
