package com.electrician.tracker.ui.util.view;

import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Small "title / big value / optional caption" boxes used for the main-screen
 * cards and a job's figures, so every total reads the same way. A job's row
 * shows the VAT split under its grand total instead of a separate table:
 * <pre>
 * Toplam (KDV dahil)   Tahsil Edilen   Kalan        Kâr (KDV hariç)
 * 12.000,00 ₺          5.000,00 ₺      7.000,00 ₺   3.000,00 ₺
 * KDV'siz 10.000 + KDV 2.000
 * </pre>
 * A box whose number is the result of a sum carries a small "i" next to its
 * title; clicking it shows the sum line by line (see {@link FigureBreakdown}).
 * A site taken on for an agreed figure gains two more boxes: what is left of
 * that figure in money, and what is left of it once the materials are counted
 * at the price they are sold on at.
 */
public final class StatBoxes {

    private static final double BOX_SPACING = 2;
    private static final double ROW_SPACING = 12;
    private static final double TITLE_SPACING = 6;

    private StatBoxes() {
    }

    /** One box; {@code caption} may be {@code null}. */
    public static VBox box(String title, String value, String caption) {
        return box(title, value, caption, null);
    }

    /** One box whose title carries the "i" that explains {@code breakdown}. */
    public static VBox box(String title, String value, String caption, FigureBreakdown breakdown) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("stat-title");
        VBox box = new VBox(BOX_SPACING, titleRow(titleLabel, breakdown));
        Label valueLabel = new Label(value);
        valueLabel.getStyleClass().add("stat-value");
        box.getChildren().add(valueLabel);
        box.getStyleClass().add("stat-box");
        if (caption != null) {
            Label captionLabel = new Label(caption);
            captionLabel.getStyleClass().add("stat-caption");
            box.getChildren().add(captionLabel);
        }
        return box;
    }

    /** The title, with the explanation mark pushed to the right of the box. */
    private static HBox titleRow(Label title, FigureBreakdown breakdown) {
        HBox row = new HBox(TITLE_SPACING, title);
        row.setAlignment(Pos.CENTER_LEFT);
        if (breakdown != null) {
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            row.getChildren().addAll(spacer, breakdown.icon());
        }
        return row;
    }

    /**
     * Grand total (with its VAT split), collected, remaining and profit of one
     * job; only the grand total when the summary carries no financial figures.
     * The boxes wrap onto a second line rather than running off the edge, so a
     * site with an agreed figure still shows all of them on a narrow window.
     */
    public static FlowPane jobRow(JobSummary summary) {
        FlowPane row = new FlowPane(ROW_SPACING, ROW_SPACING);
        row.getStyleClass().add("stat-row");
        row.getChildren().add(totalBox(summary));
        if (!summary.hasFinancials()) {
            return row;
        }
        if (summary.hasInitialBalance()) {
            row.getChildren().addAll(initialBalanceBox(summary), balanceAfterMaterialSaleBox(summary));
        }
        row.getChildren().addAll(
                box(DialogUtil.message("home.stat.collected"), Bicimlendirici.money(summary.collectedTotal()), null),
                remainingBox(summary),
                profitBox(summary));
        return row;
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
                : null;
        return box(DialogUtil.message("home.stat.total"), Bicimlendirici.money(summary.saleIncludingVat()),
                vatCaption(summary), breakdown);
    }

    /** What the customer still owes, charges less what has come in. */
    private static VBox remainingBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.remaining.title")
                .first("breakdown.line.invoiced", summary.saleIncludingVat())
                .minus("breakdown.line.collected", summary.collectedTotal())
                .result("breakdown.line.owed", summary.remaining())
                .note("breakdown.remaining.note");
        VBox box = box(DialogUtil.message("home.stat.remaining"), Bicimlendirici.money(summary.remaining()), null,
                breakdown);
        box.getStyleClass().add(summary.isFullyPaid() ? "stat-box-ok" : "stat-box-due");
        return box;
    }

    /**
     * The caption names the two figures the big number is made of, so the
     * subtraction can be done in the reader's head and comes out right. What
     * the customer has been invoiced is deliberately not here: it is a
     * different subtraction and belongs to the total box.
     */
    private static VBox initialBalanceBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.initialBalance.title")
                .first("breakdown.line.initialBalance", summary.initialBalance())
                .minus("breakdown.line.materialPurchase", summary.materialPurchaseTotal())
                .minus("breakdown.line.wages", summary.attendanceTotal(),
                        Bicimlendirici.quantity(summary.attendanceDayCount()))
                .result("breakdown.line.inHand", summary.initialBalanceRemaining())
                .note("breakdown.initialBalance.note");
        if (summary.isProfitEstimated()) {
            breakdown.note("home.stat.missingPurchasePrice",
                    String.valueOf(summary.materialPurchasePriceMissingCount()));
        }
        VBox box = box(DialogUtil.message("home.stat.initialBalance"),
                Bicimlendirici.money(summary.initialBalanceRemaining()),
                DialogUtil.message("home.stat.initialBalanceCaption",
                        Bicimlendirici.money(summary.initialBalance()),
                        Bicimlendirici.money(summary.initialBalanceSpent())),
                breakdown);
        // Only an overrun is marked; a healthy balance needs no colour of its own.
        if (summary.isInitialBalanceOverrun()) {
            box.getStyleClass().add("stat-box-due");
        }
        return box;
    }

    /**
     * How much of the agreed figure the materials have not covered yet, taken
     * at the price they are sold on at rather than what they cost. It answers
     * "how much of the job is still ahead of me", which is a different
     * question from how much money is left in hand.
     */
    private static VBox balanceAfterMaterialSaleBox(JobSummary summary) {
        FigureBreakdown breakdown = FigureBreakdown.of("breakdown.balanceAfterMaterialSale.title")
                .first("breakdown.line.initialBalance", summary.initialBalance())
                .minus("breakdown.line.materialSale", summary.materialSaleTotalExcludingVat())
                .result("breakdown.line.notCoveredYet", summary.initialBalanceAfterMaterialSale())
                .note("breakdown.balanceAfterMaterialSale.note",
                        Bicimlendirici.money(summary.materialSaleTotalIncludingVat()));
        return box(DialogUtil.message("home.stat.balanceAfterMaterialSale"),
                Bicimlendirici.money(summary.initialBalanceAfterMaterialSale()),
                DialogUtil.message("home.stat.balanceAfterMaterialSaleCaption",
                        Bicimlendirici.money(summary.initialBalance()),
                        Bicimlendirici.money(summary.materialSaleTotalExcludingVat())),
                breakdown);
    }

    private static String vatCaption(JobSummary summary) {
        if (!summary.saleVat().hasVat()) {
            return DialogUtil.message("home.stat.noVat");
        }
        return DialogUtil.message("home.stat.vatSplit", Bicimlendirici.money(summary.saleExcludingVat()),
                Bicimlendirici.money(summary.saleVatAmount()));
    }

    /** Profit, with the subtraction behind it spelled out line by line. */
    private static VBox profitBox(JobSummary summary) {
        String caption = summary.isProfitEstimated() ? DialogUtil.message("home.stat.profitEstimated") : null;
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
        return box(DialogUtil.message("home.stat.profit"), Bicimlendirici.money(summary.profit()), caption,
                breakdown);
    }
}
