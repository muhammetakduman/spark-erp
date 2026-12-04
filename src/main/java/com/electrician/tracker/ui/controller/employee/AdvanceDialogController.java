package com.electrician.tracker.ui.controller.employee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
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
 * "Avans Ver": money handed to a worker on this site before payday.
 *
 * <p>While an employee is chosen the dialog says what he is still owed for
 * this site, so the amount is typed against a figure rather than from memory.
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

    private Job job;
    private Long editingId;
    private boolean saved;
    private List<EmployeeWageSummary> wageSummaries = List.of();

    public AdvanceDialogController(EmployeeAdvanceService advanceService, EmployeeService employeeService) {
        this.advanceService = advanceService;
        this.employeeService = employeeService;
    }

    /** The site the advance belongs to, with its per-employee wage totals. */
    public void setJob(Job job, List<EmployeeWageSummary> wageSummaries) {
        this.job = job;
        this.wageSummaries = wageSummaries == null ? List.of() : wageSummaries;
        showOwed();
    }

    /** Edits an advance that was already recorded; the worker cannot be swapped. */
    public void editExisting(EmployeeAdvance advance, List<EmployeeWageSummary> summaries) {
        setJob(advance.getJob(), summaries);
        this.editingId = advance.getId();
        employeeComboBox.setValue(advance.getEmployee());
        employeeComboBox.setDisable(true);
        datePicker.setValue(advance.getAdvanceDate());
        amountField.setValue(advance.getAmount());
        noteField.setText(advance.getNote());
        showOwed();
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
     * "Mehmet Usta bu şantiyede 12.000 ₺ hak etti, 4.000 ₺ avans aldı; kalan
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
                advanceService.create(job.getId(), employee.getId(), datePicker.getValue(), amountField.getValue(),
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
