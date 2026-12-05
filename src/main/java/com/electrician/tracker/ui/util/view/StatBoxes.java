package com.electrician.tracker.ui.util.view;

import java.util.List;

import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Small "title / big value" boxes used for the main-screen cards and a job's
 * figures, so every total reads the same way.
 *
 * <p>A job's boxes carry the figure and nothing else. The arithmetic behind
 * them used to sit in a caption, which made the box as wide as its longest
 * sentence; it now lives behind the small "i" in the title
 * ({@link FigureBreakdown}), so the boxes can be narrow and all six fit on one
 * line. Anything qualifying the figure — a missing purchase price, say — is
 * written there too, at the foot of the sum it affects.
 *
 * <pre>
 * Toplam (KDV dahil) ⓘ   Şantiye Bakiyesi ⓘ   Tahsil Edilen   Kâr ⓘ      Kalan ⓘ
 * 225.292,00 ₺           939.900,00 ₺         50.000,00 ₺     153.050 ₺  175.292 ₺
 * </pre>
 */
public final class StatBoxes {

    private static final double BOX_SPACING = 2;
    private static final double ROW_SPACING = 10;
    private static final double TITLE_SPACING = 5;
    /** Below this the boxes stop being readable, so the row folds instead. */
    private static final double MIN_BOX_WIDTH = 158;
    private static final int WIDE_COLUMNS = 6;
    private static final int FOLDED_COLUMNS = 3;
    private static final int NARROW_COLUMNS = 2;

    private StatBoxes() {
    }

    /** One box; {@code caption} may be {@code null}. */
    public static VBox box(String title, String value, String caption) {
        return box(title, value, caption, null);
    }

    /** One box whose title carries the "i" that explains {@code breakdown}. */
    public static VBox box(String title, String value, String caption, FigureBreakdown breakdown) {
        VBox box = compactBox(title, value, breakdown);
        if (caption != null) {
            Label captionLabel = new Label(caption);
            captionLabel.getStyleClass().add("stat-caption");
            captionLabel.setWrapText(true);
            box.getChildren().add(captionLabel);
        }
        return box;
    }

    /** Title and figure only; everything else is behind the "i". */
    public static VBox compactBox(String title, String value, FigureBreakdown breakdown) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("stat-title");
        Label valueLabel = new Label(value);
        valueLabel.getStyleClass().add("stat-value");
        VBox box = new VBox(BOX_SPACING, titleRow(titleLabel, breakdown), valueLabel);
        box.getStyleClass().add("stat-box");
        return box;
    }

    /** The title, with the explanation "i" at the right edge. */
    private static HBox titleRow(Label title, FigureBreakdown breakdown) {
        HBox row = new HBox(TITLE_SPACING, title);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("stat-title-row");
        if (breakdown != null) {
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            row.getChildren().addAll(spacer, breakdown.icon());
        }
        return row;
    }

    /**
     * A job's figures, ending with what the customer still owes because that
     * is the one the eye looks for last.
     *
     * <p>They lay out as one band across a wide window and fold into even
     * rows of three when there is no room, rather than leaving a single box
     * stranded on a line of its own.
     */
    public static GridPane jobRow(JobSummary summary) {
        return row(jobBoxes(summary));
    }

    /**
     * Any set of boxes laid out as that band: across the window while there is
     * room, folding into even rows when there is not. Built for a job's
     * figures and used by any screen that has a handful of totals to show.
     */
    public static GridPane row(List<VBox> boxes) {
        GridPane row = new GridPane();
        row.getStyleClass().add("stat-row");
        row.setHgap(ROW_SPACING);
        row.setVgap(ROW_SPACING);
        row.setMinWidth(0);
        for (VBox box : boxes) {
            box.setMaxWidth(Double.MAX_VALUE);
            box.setMaxHeight(Double.MAX_VALUE);
        }
        layOut(row, boxes, columnsFor(boxes.size(), Double.MAX_VALUE));
        // Re-folding costs a relayout, so it happens only when the count changes.
        row.widthProperty().addListener((observable, previous, width) -> {
            int columns = columnsFor(boxes.size(), width.doubleValue());
            if (columns != row.getColumnConstraints().size()) {
                layOut(row, boxes, columns);
            }
        });
        return row;
    }

    /**
     * A site taken on for an agreed figure shows that figure and the two
     * things it is spent on, then what is left — which for such a site is the
     * profit, because the money was fixed the day the job was taken on. The
     * four read left to right as the subtraction they are.
     *
     * <p>Anything else — a service, or a site with no agreed figure — has no
     * such figure to subtract from, so its profit is still sale less cost and
     * it keeps the four figures that suit it.
     */
    private static List<VBox> jobBoxes(JobSummary summary) {
        if (!summary.hasFinancials()) {
            return List.of(totalBox(summary));
        }
        if (summary.hasInitialBalance()) {
            return List.of(agreedFigureBox(summary), materialCostBox(summary), labourBox(summary),
                    agreedFigureProfitBox(summary));
        }
        VBox collected = compactBox(DialogUtil.message("home.stat.collected"),
                Bicimlendirici.money(summary.collectedTotal()), null);
        return List.of(totalBox(summary), collected, profitBox(summary), remainingBox(summary));
    }

    /** What the site was taken on for: the figure everything else comes out of. */
    private static VBox agreedFigureBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.agreedFigure.title")
                .result("breakdown.line.initialBalance", summary.initialBalance())
                .note("breakdown.agreedFigure.note");
        return compactBox(DialogUtil.message("home.stat.agreedFigure"),
                Bicimlendirici.money(summary.initialBalance()), breakdown);
    }

    /** What the material cost to buy — not what it is sold on at. */
    private static VBox materialCostBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.materialCost.title")
                .result("breakdown.line.materialPurchase", summary.materialPurchaseTotal())
                .note("breakdown.materialCost.note");
        if (summary.isProfitEstimated()) {
            breakdown.note("home.stat.missingPurchasePrice",
                    String.valueOf(summary.materialPurchasePriceMissingCount()));
        }
        return compactBox(DialogUtil.message("home.stat.materialCost"),
                Bicimlendirici.money(summary.materialPurchaseTotal()), breakdown);
    }

    /** The wages the crew earned on this site, from the attendance sheet. */
    private static VBox labourBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.labour.title")
                .result("breakdown.line.wages", summary.attendanceTotal(),
                        Bicimlendirici.quantity(summary.attendanceDayCount()))
                .note("breakdown.labour.note");
        return compactBox(DialogUtil.message("home.stat.labour"),
                Bicimlendirici.money(summary.attendanceTotal()), breakdown);
    }

    /**
     * The agreed figure less what it was spent on. The same number the screen
     * used to call the site's balance; it is the profit, so it says so.
     */
    private static VBox agreedFigureProfitBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.agreedFigureProfit.title")
                .first("breakdown.line.initialBalance", summary.initialBalance())
                .minus("breakdown.line.materialPurchase", summary.materialPurchaseTotal())
                .minus("breakdown.line.wages", summary.attendanceTotal(),
                        Bicimlendirici.quantity(summary.attendanceDayCount()))
                .result("breakdown.line.profit", summary.agreedFigureProfit())
                .note("breakdown.agreedFigureProfit.note");
        if (summary.isProfitEstimated()) {
            breakdown.note("home.stat.missingPurchasePrice",
                    String.valueOf(summary.materialPurchasePriceMissingCount()));
        }
        VBox box = compactBox(DialogUtil.message("home.stat.profit.plain"),
                Bicimlendirici.money(summary.agreedFigureProfit()), breakdown);
        // Spending past the agreed figure means the job is losing money.
        box.getStyleClass().add(summary.isInitialBalanceOverrun() ? "stat-box-due" : "stat-box-ok");
        return box;
    }

    /** How many boxes fit across {@code width}, never more than there are. */
    private static int columnsFor(int boxCount, double width) {
        int fitting;
        if (width >= WIDE_COLUMNS * MIN_BOX_WIDTH) {
            fitting = WIDE_COLUMNS;
        } else if (width >= FOLDED_COLUMNS * MIN_BOX_WIDTH) {
            fitting = FOLDED_COLUMNS;
        } else {
            fitting = NARROW_COLUMNS;
        }
        return Math.min(fitting, boxCount);
    }

    private static void layOut(GridPane row, List<VBox> boxes, int columns) {
        row.getChildren().clear();
        row.getColumnConstraints().clear();
        for (int i = 0; i < columns; i++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / columns);
            column.setFillWidth(true);
            row.getColumnConstraints().add(column);
        }
        for (int i = 0; i < boxes.size(); i++) {
            row.add(boxes.get(i), i % columns, i / columns);
        }
    }

    /**
     * Everything the customer is charged, VAT included. A summary without
     * financial figures (a manager's) carries no breakdown: there would be
     * nothing in it to add up.
     */
    private static VBox totalBox(JobSummary summary) {
        FigureBreakdown breakdown = summary.hasFinancials()
                ? FigureBreakdown.of("breakdown.total.title")
                        .first("breakdown.line.materialSale", summary.materialSaleTotalExcludingVat())
                        .plus("breakdown.line.fees",
                                summary.saleExcludingVat().subtract(summary.materialSaleTotalExcludingVat()))
                        .plus("breakdown.line.vat", summary.saleVatAmount())
                        .result("breakdown.line.invoiced", summary.saleIncludingVat())
                        .note(summary.saleVat().hasVat() ? "breakdown.total.note" : "home.stat.noVat")
                : null;
        return compactBox(DialogUtil.message("home.stat.total"), Bicimlendirici.money(summary.saleIncludingVat()),
                breakdown);
    }

    /** What the customer still owes, charges less what has come in. */
    private static VBox remainingBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.remaining.title")
                .first("breakdown.line.invoiced", summary.saleIncludingVat())
                .minus("breakdown.line.collected", summary.collectedTotal())
                .result("breakdown.line.owed", summary.remaining())
                .note("breakdown.remaining.note");
        VBox box = compactBox(DialogUtil.message("home.stat.remaining"), Bicimlendirici.money(summary.remaining()),
                breakdown);
        box.getStyleClass().add(summary.isFullyPaid() ? "stat-box-ok" : "stat-box-due");
        return box;
    }

    /** Profit, with the subtraction behind it spelled out line by line. */
    private static VBox profitBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.profit.title")
                .first("breakdown.line.saleExcludingVat", summary.saleExcludingVat())
                .minus("breakdown.line.materialPurchase", summary.materialPurchaseTotal())
                .minus("breakdown.line.wages", summary.attendanceTotal(),
                        Bicimlendirici.quantity(summary.attendanceDayCount()))
                .result("breakdown.line.profit", summary.profit())
                .note("breakdown.profit.note");
        if (summary.isProfitEstimated()) {
            breakdown.note("home.stat.missingPurchasePrice",
                    String.valueOf(summary.materialPurchasePriceMissingCount()));
        }
        return compactBox(DialogUtil.message("home.stat.profit"), Bicimlendirici.money(summary.profit()),
                breakdown);
    }
}
