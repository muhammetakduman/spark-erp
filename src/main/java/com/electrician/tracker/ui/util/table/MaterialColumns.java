package com.electrician.tracker.ui.util.table;

import java.util.Comparator;

import com.electrician.tracker.domain.material.MaterialItem;
import com.electrician.tracker.service.material.MaterialPriceCalculator;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.format.VatLabels;
import com.electrician.tracker.ui.util.theme.AppIcon;
import com.electrician.tracker.ui.util.theme.IconSize;
import com.electrician.tracker.ui.util.theme.Icons;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

/**
 * Material table columns shared by the site and service screens, so both
 * show VAT the same way: a "KDV" column and a grey "(KDV dahil)" note next
 * to the line total of VAT-inclusive lines.
 */
public final class MaterialColumns {

    private static final double NOTE_GAP = 6;

    private MaterialColumns() {
    }

    public static TableColumn<MaterialItem, String> vatColumn() {
        TableColumn<MaterialItem, String> column = new TableColumn<>(DialogUtil.message("material.field.vatRate"));
        bindVat(column);
        return column;
    }

    /**
     * The rate, and an icon saying what it did to the price: a tick where the
     * figure is the one that was typed, a plus where VAT was put on top of it
     * and the customer is charged more than the line's own price.
     */
    public static void bindVat(TableColumn<MaterialItem, String> column) {
        TableSorting.text(column, item -> VatLabels.describe(item.getVatRate(), item.getVatIncluded()));
        column.setCellFactory(ignored -> new VatCell());
    }

    private static final class VatCell extends TableCell<MaterialItem, String> {
        @Override
        protected void updateItem(String text, boolean empty) {
            super.updateItem(text, empty);
            MaterialItem item = empty || getTableRow() == null ? null : getTableRow().getItem();
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            setText(text);
            if (item.getVatRate() == null) {
                setGraphic(null);
                return;
            }
            boolean addedOnTop = !Boolean.TRUE.equals(item.getVatIncluded());
            setGraphic(Icons.of(addedOnTop ? AppIcon.PRICE_INCREASED : AppIcon.PRICE_AS_TYPED, IconSize.BADGE));
            setTooltip(new Tooltip(DialogUtil.message(addedOnTop
                    ? "vat.cell.addedOnTop" : "vat.cell.alreadyInside")));
        }
    }

    public static TableColumn<MaterialItem, MaterialItem> totalColumn() {
        TableColumn<MaterialItem, MaterialItem> column = new TableColumn<>(DialogUtil.message("material.field.total"));
        bindTotal(column);
        return column;
    }

    /** Sorted by the line total as a number. */
    public static void bindTotal(TableColumn<MaterialItem, MaterialItem> column) {
        column.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue()));
        column.setCellFactory(col -> new TotalCell());
        column.setComparator(Comparator.comparing(MaterialPriceCalculator::saleTotal,
                Comparator.nullsLast(Comparator.naturalOrder())));
    }

    /** A product column showing "Marka — Ürün", sorted in Turkish order. */
    public static void bindProduct(TableColumn<MaterialItem, String> column) {
        TableSorting.text(column, item -> item.getProduct().getDisplayName());
    }

    private static final class TotalCell extends TableCell<MaterialItem, MaterialItem> {
        private final Label amountLabel = new Label();
        private final Label noteLabel = new Label(DialogUtil.message("vat.note.included"));
        private final HBox box = new HBox(NOTE_GAP, amountLabel, noteLabel);

        private TotalCell() {
            noteLabel.getStyleClass().add("vat-note");
        }

        @Override
        protected void updateItem(MaterialItem item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                return;
            }
            amountLabel.setText(Bicimlendirici.money(MaterialPriceCalculator.saleTotal(item)));
            boolean included = item.getVatRate() != null && Boolean.TRUE.equals(item.getVatIncluded());
            noteLabel.setVisible(included);
            noteLabel.setManaged(included);
            setGraphic(box);
        }
    }
}
