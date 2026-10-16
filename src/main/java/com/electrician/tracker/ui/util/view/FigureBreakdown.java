package com.electrician.tracker.ui.util.view;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.dialog.SparkDialog;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.theme.AppIcon;
import com.electrician.tracker.ui.util.theme.IconSize;
import com.electrician.tracker.ui.util.theme.Icons;
import javafx.event.Event;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * The arithmetic behind one figure, opened by the small "i" next to it: the
 * amounts that went in, the ones that came off, and the total they make. The
 * point is that the reader can add the column up themselves and get the same
 * answer — a figure nobody can check is a figure nobody trusts, and this
 * programme decides what a month earned and what is owed.
 *
 * <pre>
 * FigureBreakdown.of("breakdown.initialBalance.title")
 *         .first("breakdown.line.initialBalance", summary.initialBalance())
 *         .minus("breakdown.line.materialPurchase", summary.materialPurchaseTotal())
 *         .minus("breakdown.line.wages", summary.attendanceTotal())
 *         .result("breakdown.line.inHand", summary.initialBalanceRemaining());
 * </pre>
 */
public final class FigureBreakdown {

    private static final double GRID_HGAP = 14;
    private static final double GRID_VGAP = 4;
    private static final double CONTENT_SPACING = 8;
    private static final double SIGN_COLUMN_WIDTH = 14;
    private static final String PLUS = "+";
    private static final String MINUS = "−";

    private final String title;
    private final List<Entry> entries = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private Entry total;

    private FigureBreakdown(String title) {
        this.title = title;
    }

    /** {@code titleKey} is a message key ("Kâr nasıl hesaplandı?"). */
    public static FigureBreakdown of(String titleKey) {
        return new FigureBreakdown(DialogUtil.message(titleKey));
    }

    /** The figure the sum starts from; it carries no sign. */
    public FigureBreakdown first(String labelKey, BigDecimal amount, Object... labelArgs) {
        return add(null, labelKey, amount, labelArgs);
    }

    public FigureBreakdown plus(String labelKey, BigDecimal amount, Object... labelArgs) {
        return add(PLUS, labelKey, amount, labelArgs);
    }

    public FigureBreakdown minus(String labelKey, BigDecimal amount, Object... labelArgs) {
        return add(MINUS, labelKey, amount, labelArgs);
    }

    /** The answer, printed below a rule. */
    public FigureBreakdown result(String labelKey, BigDecimal amount, Object... labelArgs) {
        total = new Entry(null, label(labelKey, labelArgs), amount);
        return this;
    }

    /** A sentence under the sum: a caveat, or what the figure does not include. */
    public FigureBreakdown note(String noteKey, Object... args) {
        notes.add(label(noteKey, args));
        return this;
    }

    /**
     * The small round "i" that opens this breakdown. It swallows the mouse
     * click so a card that navigates on click does not also navigate.
     */
    public Button icon() {
        Button button = new Button();
        button.setGraphic(Icons.of(AppIcon.INFO, IconSize.BADGE));
        button.getStyleClass().add("figure-info-button");
        button.setFocusTraversable(false);
        button.setTooltip(new javafx.scene.control.Tooltip(DialogUtil.message("breakdown.action.open")));
        button.setOnAction(event -> show());
        button.setOnMouseClicked(Event::consume);
        return button;
    }

    public void show() {
        SparkDialog.builder(SparkDialog.Kind.INFO)
                .title(title)
                .content(content())
                .primary(DialogUtil.message("action.ok"))
                .build()
                .showAndWait();
    }

    private FigureBreakdown add(String sign, String labelKey, BigDecimal amount, Object... labelArgs) {
        entries.add(new Entry(sign, label(labelKey, labelArgs), amount));
        return this;
    }

    private static String label(String key, Object... args) {
        return args.length == 0 ? DialogUtil.message(key) : DialogUtil.message(key, args);
    }

    private Node content() {
        GridPane grid = new GridPane();
        grid.setHgap(GRID_HGAP);
        grid.setVgap(GRID_VGAP);
        grid.getStyleClass().add("breakdown-grid");
        ColumnConstraints signColumn = new ColumnConstraints(SIGN_COLUMN_WIDTH);
        ColumnConstraints labelColumn = new ColumnConstraints();
        labelColumn.setHgrow(Priority.ALWAYS);
        ColumnConstraints amountColumn = new ColumnConstraints();
        amountColumn.setHalignment(HPos.RIGHT);
        grid.getColumnConstraints().addAll(signColumn, labelColumn, amountColumn);

        int row = 0;
        for (Entry entry : entries) {
            addRow(grid, row++, entry, false);
        }
        VBox box = new VBox(CONTENT_SPACING, grid);
        if (total != null) {
            GridPane totalGrid = new GridPane();
            totalGrid.setHgap(GRID_HGAP);
            totalGrid.getColumnConstraints().addAll(signColumn, labelColumn, amountColumn);
            addRow(totalGrid, 0, total, true);
            box.getChildren().addAll(new Separator(), totalGrid);
        }
        for (String note : notes) {
            Label label = new Label(note);
            label.getStyleClass().add("breakdown-note");
            label.setWrapText(true);
            box.getChildren().add(label);
        }
        return box;
    }

    private static void addRow(GridPane grid, int row, Entry entry, boolean strong) {
        Label sign = new Label(entry.sign() == null ? "" : entry.sign());
        Label text = new Label(entry.label());
        text.setWrapText(true);
        Label amount = new Label(Bicimlendirici.money(entry.amount()));
        String amountClass = strong ? "breakdown-result" : "breakdown-amount";
        sign.getStyleClass().add(strong ? "breakdown-result" : "breakdown-sign");
        text.getStyleClass().add(strong ? "breakdown-result" : "breakdown-label");
        amount.getStyleClass().add(amountClass);
        grid.add(sign, 0, row);
        grid.add(text, 1, row);
        grid.add(amount, 2, row);
    }

    /** One line: an optional sign, what it is, and how much. */
    private record Entry(String sign, String label, BigDecimal amount) {
    }
}
