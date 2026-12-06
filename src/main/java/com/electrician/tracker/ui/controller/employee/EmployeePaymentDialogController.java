package com.electrician.tracker.ui.controller.employee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.PaymentKind;
import com.electrician.tracker.dto.employee.EmployeePaymentLine;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.service.employee.EmployeePaymentService;
import com.electrician.tracker.service.employee.EmployeeService;
import com.electrician.tracker.ui.util.control.DecimalField;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Money handed to a worker: "Avans Ver" or "Ödeme Yap", the same form with
 * the kind switched.
 *
 * <p>No job is asked for, because none is owed one. A man is paid for his
 * week, and the week may have been spent across three sites.
 *
 * <p>While an employee is chosen the dialog says what he has earned and taken
 * so far, so the amount is typed against a figure rather than from memory —
 * and for a wage payment it fills in what is left, because settling up is the
 * whole reason that button exists. A figure already typed is never
 * overwritten.
 */
@Component
@Scope("prototype")
public class EmployeePaymentDialogController {

    private final EmployeePaymentService paymentService;
    private final EmployeeService employeeService;

    @FXML
    private ToggleGroup kindGroup;
    @FXML
    private ToggleButton advanceToggle;
    @FXML
    private ToggleButton wageToggle;
    @FXML
    private ComboBox<Employee> employeeComboBox;
    @FXML
    private DatePicker datePicker;
    @FXML
    private DecimalField amountField;
    @FXML
    private TextField noteField;
    @FXML
    private Label owedLabel;
    @FXML
    private Label payRemainderLink;

    private Long editingId;
    private boolean saved;
    private List<EmployeeWageSummary> wageSummaries = List.of();

    public EmployeePaymentDialogController(EmployeePaymentService paymentService, EmployeeService employeeService) {
        this.paymentService = paymentService;
        this.employeeService = employeeService;
    }

    /**
     * The per-employee totals the screen is showing, used to say where the
     * chosen man stands. Pass an empty list and the dialog says nothing.
     */
    public void setContext(List<EmployeeWageSummary> wageSummaries) {
        this.wageSummaries = wageSummaries == null ? List.of() : wageSummaries;
        showOwed();
    }

    /** Opens as "Avans Ver" or "Ödeme Yap". */
    public void setKind(PaymentKind kind) {
        kindGroup.selectToggle(kind == PaymentKind.WAGE ? wageToggle : advanceToggle);
        showOwed();
    }

    /** Edits a payment already recorded; the worker cannot be swapped. */
    public void editExisting(EmployeePaymentLine line, List<EmployeeWageSummary> summaries) {
        setContext(summaries);
        this.editingId = line.id();
        setKind(line.kind());
        selectEmployee(line.employeeId());
        employeeComboBox.setDisable(true);
        datePicker.setValue(line.date());
        amountField.setValue(line.amount());
        noteField.setText(line.note());
        showOwed();
    }

    /** Opens with a worker already chosen, e.g. from a selected row. */
    public void selectEmployee(Long employeeId) {
        if (employeeId == null) {
            return;
        }
        employeeComboBox.getItems().stream()
                .filter(employee -> employeeId.equals(employee.getId()))
                .findFirst()
                .ifPresent(employeeComboBox::setValue);
    }

    public boolean isSaved() {
        return saved;
    }

    @FXML
    private void initialize() {
        datePicker.setValue(LocalDate.now());
        advanceToggle.setSelected(true);
        employeeComboBox.getItems().setAll(employeeService.findAllActive());
        employeeComboBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Employee employee) {
                return employee == null ? "" : employee.getName();
            }

            @Override
            public Employee fromString(String string) {
                return null;
            }
        });
        employeeComboBox.valueProperty().addListener((obs, old, chosen) -> showOwed());
        // A segmented pair must never end up with neither side chosen.
        kindGroup.selectedToggleProperty().addListener((obs, old, chosen) -> {
            if (chosen == null) {
                kindGroup.selectToggle(old);
                return;
            }
            showOwed();
        });
        showOwed();
    }

    private PaymentKind selectedKind() {
        return wageToggle.isSelected() ? PaymentKind.WAGE : PaymentKind.ADVANCE;
    }

    /**
     * "Mehmet Usta: hak ediş 12.000 ₺ · avans 4.000 ₺ · ödenen 0,00 ₺ · kalan
     * 8.000 ₺", and for a wage payment the remainder is filled in.
     */
    private void showOwed() {
        Employee employee = employeeComboBox == null ? null : employeeComboBox.getValue();
        if (employee == null) {
            setText(owedLabel, null);
            setText(payRemainderLink, null);
            return;
        }
        EmployeeWageSummary summary = wageSummaries.stream()
                .filter(row -> employee.getId().equals(row.employeeId()))
                .findFirst()
                .orElse(null);
        if (summary == null) {
            setText(owedLabel, DialogUtil.message("advance.owed.noDays", employee.getName()));
            setText(payRemainderLink, null);
            return;
        }
        setText(owedLabel, DialogUtil.message("payment.owed", employee.getName(),
                Bicimlendirici.money(summary.totalWage()),
                Bicimlendirici.money(zeroIfNull(summary.advanceTotal())),
                Bicimlendirici.money(zeroIfNull(summary.wagePaidTotal())),
                Bicimlendirici.money(summary.remainingPayment())));
        offerTheRemainder(summary);
    }

    /** Settling up is the point of "Ödeme Yap", so the balance is typed in for you. */
    private void offerTheRemainder(EmployeeWageSummary summary) {
        BigDecimal remaining = summary.remainingPayment();
        boolean worthOffering = editingId == null && selectedKind() == PaymentKind.WAGE
                && remaining != null && remaining.signum() > 0;
        if (!worthOffering) {
            setText(payRemainderLink, null);
            return;
        }
        if (amountField.getText() == null || amountField.getText().isBlank()) {
            amountField.setValue(remaining);
        }
        setText(payRemainderLink, DialogUtil.message("payment.fillsRemainder",
                Bicimlendirici.money(remaining)));
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static void setText(Label label, String text) {
        if (label == null) {
            return;
        }
        label.setText(text == null ? "" : text);
        label.setVisible(text != null);
        label.setManaged(text != null);
    }

    @FXML
    private void onSave() {
        try {
            Employee employee = employeeComboBox.getValue();
            if (employee == null) {
                DialogUtil.showErrorMessage("error.advance.employeeRequired");
                return;
            }
            if (editingId == null) {
                paymentService.create(employee.getId(), datePicker.getValue(), amountField.getValue(),
                        selectedKind(), noteField.getText());
            } else {
                paymentService.update(editingId, datePicker.getValue(), amountField.getValue(),
                        selectedKind(), noteField.getText());
            }
            saved = true;
            closeStage();
        } catch (NumberFormatException e) {
            DialogUtil.showErrorMessage("error.employeePayment.amountRequired");
        } catch (RuntimeException ex) {
            DialogUtil.showError(ex);
        }
    }

    @FXML
    private void onCancel() {
        closeStage();
    }

    private void closeStage() {
        ((Stage) datePicker.getScene().getWindow()).close();
    }
}
