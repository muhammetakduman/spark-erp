package com.electrician.tracker.ui.controller.employee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.dto.employee.EmployeeAdvanceLine;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.service.employee.EmployeeAdvanceService;
import com.electrician.tracker.service.employee.EmployeeService;
import com.electrician.tracker.ui.util.control.DecimalField;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * "Avans Ver": money handed to a worker before payday.
 *
 * <p>No job is asked for, because none is owed one. A man is paid for his
 * week, and the week may have been spent across three sites; whoever counts
 * out the cash is not deciding which job it comes out of.
 *
 * <p>While an employee is chosen the dialog says what he has earned and taken
 * so far in the range the screen is showing, so the amount is typed against a
 * figure rather than from memory.
 */
@Component
@Scope("prototype")
public class AdvanceDialogController {

    private final EmployeeAdvanceService advanceService;
    private final EmployeeService employeeService;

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

    private Long editingId;
    private boolean saved;
    private List<EmployeeWageSummary> wageSummaries = List.of();

    public AdvanceDialogController(EmployeeAdvanceService advanceService, EmployeeService employeeService) {
        this.advanceService = advanceService;
        this.employeeService = employeeService;
    }

    /**
     * The per-employee totals the screen is currently showing, used only to
     * say what each man stands at. Pass an empty list and the dialog simply
     * says nothing.
     */
    public void setContext(List<EmployeeWageSummary> wageSummaries) {
        this.wageSummaries = wageSummaries == null ? List.of() : wageSummaries;
        showOwed();
    }

    /**
     * Edits an advance already recorded; the worker cannot be swapped. Takes
     * the row the screen is holding rather than the entity, so nothing has to
     * be re-read and no lazy association is walked off the UI thread.
     */
    public void editExisting(EmployeeAdvanceLine line, List<EmployeeWageSummary> summaries) {
        setContext(summaries);
        this.editingId = line.id();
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
        showOwed();
    }

    /**
     * "Mehmet Usta bu aralıkta 12.000 ₺ hak etti, 4.000 ₺ avans aldı; kalan
     * 8.000 ₺." Without it the amount would be typed blind.
     */
    private void showOwed() {
        Employee employee = employeeComboBox == null ? null : employeeComboBox.getValue();
        if (employee == null) {
            setOwedText(null);
            return;
        }
        wageSummaries.stream()
                .filter(summary -> employee.getId().equals(summary.employeeId()))
                .findFirst()
                .ifPresentOrElse(summary -> setOwedText(DialogUtil.message("advance.owed",
                        employee.getName(),
                        Bicimlendirici.money(summary.totalWage()),
                        Bicimlendirici.money(summary.advanceTotal() == null
                                ? BigDecimal.ZERO : summary.advanceTotal()),
                        Bicimlendirici.money(summary.remainingPayment()))),
                        () -> setOwedText(DialogUtil.message("advance.owed.noDays", employee.getName())));
    }

    private void setOwedText(String text) {
        if (owedLabel == null) {
            return;
        }
        owedLabel.setText(text == null ? "" : text);
        owedLabel.setVisible(text != null);
        owedLabel.setManaged(text != null);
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
                advanceService.create(employee.getId(), datePicker.getValue(), amountField.getValue(),
                        noteField.getText());
            } else {
                advanceService.update(editingId, datePicker.getValue(), amountField.getValue(), noteField.getText());
            }
            saved = true;
            closeStage();
        } catch (NumberFormatException e) {
            DialogUtil.showErrorMessage("error.advance.amountRequired");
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
