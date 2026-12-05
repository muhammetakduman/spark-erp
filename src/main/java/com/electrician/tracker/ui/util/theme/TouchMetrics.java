package com.electrician.tracker.ui.util.theme;

import javafx.scene.control.TableColumn;

/**
 * The few sizes touch mode cannot set from a stylesheet.
 *
 * <p>A table's height is worked out in Java — rows times a row height, so the
 * table ends exactly after its last row instead of trailing empty space — and
 * {@code setFixedCellSize} overrides the stylesheet outright. Left alone,
 * touch mode would widen every control and then show four 44-pixel rows in
 * the space measured for six 28-pixel ones, or keep the old row height where
 * the cell size was pinned in code.
 *
 * <p>{@link #TOUCH_ROW} is the same number as {@code -fx-cell-size} in
 * touch.css. They have to agree: one decides how tall a row is drawn, the
 * other how much room is reserved for it.
 */
public final class TouchMetrics {

    /** Matches {@code .table-row-cell { -fx-cell-size }} in touch.css. */
    private static final double TOUCH_ROW = 44;
    /** A taller header: 44 of pref-height plus the border app.css draws. */
    private static final double TOUCH_HEADER = 48;

    private TouchMetrics() {
    }

    /**
     * A row's height: what the screen was designed with, or a fingertip in
     * touch mode — whichever is taller, so a screen that already uses roomy
     * rows is never shrunk.
     */
    public static double rowHeight(double designed) {
        return Stylesheets.isTouch() ? Math.max(designed, TOUCH_ROW) : designed;
    }

    public static double headerHeight(double designed) {
        return Stylesheets.isTouch() ? Math.max(designed, TOUCH_HEADER) : designed;
    }

    /**
     * Drops a column on a tablet. Only for one a reader loses nothing by —
     * a figure another column already implies, or a column that is bulk text
     * repeated from elsewhere on the screen. A money column is never one of
     * these: a table that hides what something cost is worse than a table
     * that scrolls.
     *
     * <p>Read when the table is built, so a screen already open when the mode
     * is switched keeps its columns until it is opened again.
     */
    public static void hideSecondaryOnTouch(TableColumn<?, ?>... columns) {
        if (!Stylesheets.isTouch()) {
            return;
        }
        for (TableColumn<?, ?> column : columns) {
            column.setVisible(false);
        }
    }
}
