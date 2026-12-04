package com.electrician.tracker.ui.util.control;

import java.math.BigDecimal;
import java.util.List;

import com.electrician.tracker.dto.common.VatBreakdown;
import com.electrician.tracker.service.common.KdvHesaplayici;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.theme.AppIcon;
import com.electrician.tracker.ui.util.theme.IconSize;
import com.electrician.tracker.ui.util.theme.Icons;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

/**
 * Says what happens to the price that was just typed, and makes the one case
 * that changes it an act of its own.
 *
 * <pre>
 *   KDV:  [ Yok ] [ KDV dahil ] [ + KDV ekle ▾ ]      ⓘ KDV'siz: 1.000,00 ₺
 * </pre>
 *
 * The first two leave the figure alone — "Yok" means there is no VAT in it,
 * "KDV dahil" means the VAT is already inside it — and both are marked with a
 * small icon saying the price is used as written. Only "+ KDV ekle" puts
 * anything on top, and it has to be pressed for that to happen, with the rate
 * chosen from it.
 *
 * <p>It used to be one drop-down of seven options where "%20 KDV hariç" sat a
 * line away from "%20 KDV dahil"; of 83 material lines in a real database, 62
 * had ended up on the one that silently added a fifth to the price. A control
 * for money should make the number that grows the hardest one to pick by
 * accident.
 *
 * <p>The amounts themselves are {@link KdvHesaplayici}'s work; this only
 * chooses the rate and whether it is already included. Usable from FXML.
 */
public class VatSelector extends HBox {

    private static final List<Integer> RATES = List.of(20, 10, 1);
    private static final int DEFAULT_RATE = 20;
    private static final double SPACING = 6;

    private final ToggleGroup modes = new ToggleGroup();
    private final ToggleButton noneButton = new ToggleButton(DialogUtil.message("vat.mode.none"));
    private final ToggleButton includedButton = new ToggleButton(DialogUtil.message("vat.mode.included"));
    private final MenuButton addButton = new MenuButton(DialogUtil.message("vat.mode.add"));
    private final ToggleButton addedButton = new ToggleButton();
    private final Label hintLabel = new Label();

    private DecimalField amountField;
    private Runnable onChange = () -> { };
    /** The rate behind the two VAT modes; the buttons only say how it is applied. */
    private int rate = DEFAULT_RATE;
    private boolean updating;

    public VatSelector() {
        super(SPACING);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("vat-selector");
        hintLabel.getStyleClass().add("vat-hint");

        noneButton.setToggleGroup(modes);
        includedButton.setToggleGroup(modes);
        addedButton.setToggleGroup(modes);
        noneButton.getStyleClass().add("vat-mode");
        includedButton.getStyleClass().add("vat-mode");
        addedButton.getStyleClass().addAll("vat-mode", "vat-mode-added");
        addButton.getStyleClass().add("vat-mode");
        addedButton.setVisible(false);
        addedButton.setManaged(false);

        noneButton.setTooltip(new Tooltip(DialogUtil.message("vat.mode.none.tip")));
        includedButton.setTooltip(new Tooltip(DialogUtil.message("vat.mode.included.tip")));
        addButton.setTooltip(new Tooltip(DialogUtil.message("vat.mode.add.tip")));
        for (Integer option : RATES) {
            MenuItem item = new MenuItem(DialogUtil.message("vat.option.excluding", String.valueOf(option)));
            item.setOnAction(event -> chooseAdded(option));
            addButton.getItems().add(item);
        }

        noneButton.setOnAction(event -> keepSelected(noneButton));
        includedButton.setOnAction(event -> keepSelected(includedButton));
        // Pressing the pill again drops back to "no VAT added".
        addedButton.setOnAction(event -> select(noneButton));
        modes.selectedToggleProperty().addListener((obs, previous, current) -> changed());

        getChildren().addAll(noneButton, includedButton, addButton, addedButton, hintLabel);
        select(noneButton);
    }

    public void setOnChange(Runnable onChange) {
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    /** Shows the other side of this field's amount next to the buttons. */
    public void bindAmount(DecimalField field) {
        this.amountField = field;
        field.textProperty().addListener((obs, o, n) -> refreshHint());
        refreshHint();
    }

    /** The chosen rate, or {@code null} when no VAT applies. */
    public Integer getRate() {
        return modes.getSelectedToggle() == noneButton ? null : rate;
    }

    /** True when the amount already contains the VAT; {@code null} without a rate. */
    public Boolean getIncluded() {
        if (modes.getSelectedToggle() == noneButton) {
            return null;
        }
        return modes.getSelectedToggle() == includedButton;
    }

    public void setValue(Integer rate, Boolean included) {
        updating = true;
        try {
            if (rate == null) {
                this.rate = DEFAULT_RATE;
                select(noneButton);
            } else {
                this.rate = rate;
                if (Boolean.TRUE.equals(included)) {
                    select(includedButton);
                } else {
                    showAdded();
                    select(addedButton);
                }
            }
        } finally {
            updating = false;
        }
        changed();
    }

    public void clear() {
        setValue(null, null);
    }

    /** "+ %20 KDV" chosen from the menu: the only path that grows the price. */
    private void chooseAdded(int chosen) {
        this.rate = chosen;
        showAdded();
        select(addedButton);
    }

    private void showAdded() {
        addedButton.setText(DialogUtil.message("vat.mode.added", String.valueOf(rate)));
        addedButton.setVisible(true);
        addedButton.setManaged(true);
        addButton.setVisible(false);
        addButton.setManaged(false);
    }

    private void hideAdded() {
        addedButton.setVisible(false);
        addedButton.setManaged(false);
        addButton.setVisible(true);
        addButton.setManaged(true);
    }

    private void select(ToggleButton button) {
        modes.selectToggle(button);
        if (button != addedButton) {
            hideAdded();
        }
    }

    /** A toggle group lets its button be unselected by a second click; these may not be. */
    private void keepSelected(ToggleButton button) {
        if (modes.getSelectedToggle() == null) {
            modes.selectToggle(button);
        }
        if (button != addedButton) {
            hideAdded();
        }
    }

    private void changed() {
        refreshHint();
        if (!updating) {
            onChange.run();
        }
    }

    /**
     * The icon says whether the typed figure is the price; the text gives the
     * other side of it, so both halves are on screen before anything is saved.
     */
    private void refreshHint() {
        Integer chosenRate = getRate();
        BigDecimal amount = amountValue();
        boolean untouched = chosenRate == null || Boolean.TRUE.equals(getIncluded());
        hintLabel.setGraphic(Icons.of(untouched ? AppIcon.PRICE_AS_TYPED : AppIcon.PRICE_INCREASED,
                IconSize.BADGE));
        hintLabel.getStyleClass().remove("vat-hint-added");
        if (!untouched) {
            hintLabel.getStyleClass().add("vat-hint-added");
        }
        if (chosenRate == null) {
            hintLabel.setText(DialogUtil.message("vat.hint.asTyped"));
            return;
        }
        if (amount == null) {
            hintLabel.setText(DialogUtil.message(untouched ? "vat.hint.asTyped" : "vat.hint.willAdd",
                    String.valueOf(chosenRate)));
            return;
        }
        VatBreakdown breakdown = KdvHesaplayici.calculate(
                List.of(new KdvHesaplayici.Line(amount, chosenRate, getIncluded())));
        hintLabel.setText(untouched
                ? DialogUtil.message("vat.hint.withoutVat", Bicimlendirici.money(breakdown.excludingVat()))
                : DialogUtil.message("vat.hint.withVat", Bicimlendirici.money(breakdown.includingVat())));
    }

    private BigDecimal amountValue() {
        if (amountField == null) {
            return null;
        }
        try {
            return amountField.getValue();
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
