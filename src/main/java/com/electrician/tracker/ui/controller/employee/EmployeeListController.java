package com.electrician.tracker.ui.controller.employee;

import java.math.BigDecimal;
import java.util.List;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.dto.employee.EmployeeAccount;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.service.employee.EmployeeService;
import com.electrician.tracker.service.exception.ReferencedEntityException;
import com.electrician.tracker.ui.util.theme.AppIcon;
import com.electrician.tracker.ui.util.dialog.BulkDeleteFlow;
import com.electrician.tracker.ui.util.table.BulkSelection;
import com.electrician.tracker.ui.util.navigation.ContentNavigator;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.view.EmptyState;
import com.electrician.tracker.ui.util.dialog.ModalStageOpener;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.table.TableSorting;
import com.electrician.tracker.ui.util.task.TaskRunner;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The personnel list, which doubles as the wage ledger: next to each man, what
 * he has worked all told, what that earned, what he has already been handed
 * and the difference — the figure that actually gets paid.
 *
 * <p>Lifetime rather than monthly on purpose. "What do I owe Serkan" has no
 * date range in it; the month is the Personel Puantajı screen's question.
 */
@Component
@Scope("prototype")
public class EmployeeListController {

    private static final String FORM_FXML = "/fxml/employee_form.fxml";
    private static final String ATTENDANCE_FXML = "/fxml/employee_attendance.fxml";
    private static final int DOUBLE_CLICK = 2;

    private final EmployeeService employeeService;
    private final ModalStageOpener modalStageOpener;
    private final TaskRunner taskRunner;
    private final ContentNavigator contentNavigator;
    private final AccessControl accessControl;

    @FXML
    private TableView<EmployeeAccount> table;
    @FXML
    private TableColumn<EmployeeAccount, String> nameColumn;
    @FXML
    private TableColumn<EmployeeAccount, BigDecimal> wageColumn;
    @FXML
    private TableColumn<EmployeeAccount, BigDecimal> dayCountColumn;
    @FXML
    private TableColumn<EmployeeAccount, BigDecimal> earnedColumn;
    @FXML
    private TableColumn<EmployeeAccount, BigDecimal> advanceColumn;
    @FXML
    private TableColumn<EmployeeAccount, BigDecimal> wagePaidColumn;
    @FXML
    private TableColumn<EmployeeAccount, BigDecimal> remainingColumn;
    @FXML
    private TableColumn<EmployeeAccount, String> settlementColumn;
    @FXML
    private Button deleteButton;
    @FXML
    private TableColumn<EmployeeAccount, String> masterColumn;
    @FXML
    private TableColumn<EmployeeAccount, String> activeColumn;
    @FXML
    private ProgressIndicator loadingIndicator;

    public EmployeeListController(EmployeeService employeeService, ModalStageOpener modalStageOpener,
            TaskRunner taskRunner, ContentNavigator contentNavigator, AccessControl accessControl) {
        this.employeeService = employeeService;
        this.modalStageOpener = modalStageOpener;
        this.taskRunner = taskRunner;
        this.contentNavigator = contentNavigator;
        this.accessControl = accessControl;
    }

    @FXML
    private void initialize() {
        table.setPlaceholder(EmptyState.of(AppIcon.EMPLOYEES, "employees.emptyState",
                "employee.action.new", this::onNew));
        TableSorting.text(nameColumn, account -> account.employee().getName());
        TableSorting.number(dayCountColumn, EmployeeAccount::dayCount, Bicimlendirici::days);
        if (accessControl.canViewFinancials()) {
            TableSorting.money(wageColumn, account -> account.employee().getDefaultDailyWage());
            TableSorting.money(earnedColumn, EmployeeAccount::totalWage);
            TableSorting.money(advanceColumn, EmployeeAccount::advanceTotal);
            TableSorting.money(wagePaidColumn, EmployeeAccount::wagePaidTotal);
            TableSorting.money(remainingColumn, EmployeeAccount::remainingPayment);
            TableSorting.text(settlementColumn, EmployeeListController::settlementLabel);
        } else {
            // Wages, advances and what is left of them are all money.
            table.getColumns().removeAll(wageColumn, earnedColumn, advanceColumn, wagePaidColumn,
                    remainingColumn, settlementColumn);
        }
        TableSorting.text(masterColumn, account -> yesNo(account.employee().isMaster()));
        TableSorting.text(activeColumn, account -> yesNo(account.employee().isActive()));
        deleteButton.setVisible(accessControl.isAdmin());
        deleteButton.setManaged(accessControl.isAdmin());
        if (accessControl.isAdmin()) {
            BulkSelection.forTable(table, account -> account.employee().getId(), this::deleteSelected);
        }
        table.setRowFactory(tv -> {
            TableRow<EmployeeAccount> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == DOUBLE_CLICK && !row.isEmpty()) {
                    openAttendanceDetail(row.getItem().employee());
                }
            });
            row.itemProperty().addListener((obs, old, account) -> {
                row.getStyleClass().remove("table-row-due");
                if (account != null && account.settlement() == EmployeeAccount.Settlement.OVERDRAWN) {
                    row.getStyleClass().add("table-row-due");
                }
            });
            return row;
        });
        refresh();
    }

    /** "Ödenecek" · "Ödendi" · "Fazla avans", or nothing for a man with no history. */
    private static String settlementLabel(EmployeeAccount account) {
        EmployeeAccount.Settlement settlement = account.settlement();
        if (settlement == null) {
            return "";
        }
        return switch (settlement) {
            case OWED -> DialogUtil.message("employee.settlement.owed");
            case SETTLED -> DialogUtil.message("employee.settlement.settled");
            case OVERDRAWN -> DialogUtil.message("employee.settlement.overdrawn");
            case NOTHING_YET -> DialogUtil.message("employee.settlement.nothingYet");
        };
    }

    private static String yesNo(boolean value) {
        return DialogUtil.message(value ? "common.yes" : "common.no");
    }

    private void openAttendanceDetail(Employee employee) {
        contentNavigator.<EmployeeAttendanceController>show(ATTENDANCE_FXML,
                controller -> controller.selectEmployee(employee.getId()));
    }

    private void refresh() {
        taskRunner.run(employeeService::loadAccounts, this::showEmployees, loadingIndicator, table);
    }

    /** "Seçilenleri Sil": employees with attendance are skipped and can be made inactive instead. */
    private void deleteSelected(List<EmployeeAccount> accounts) {
        BulkDeleteFlow.of(accounts.stream().map(EmployeeAccount::employee).toList(),
                        Employee::getId, Employee::getName)
                .itemCount("bulk.count.employees")
                .delete(employeeService::deleteAll)
                .deactivate(employeeService::deactivateAll)
                .afterwards(this::refresh)
                .run();
    }

    private void showEmployees(List<EmployeeAccount> accounts) {
        table.setItems(TableSorting.sorted(accounts,
                java.util.Comparator.comparing(EmployeeAccount::employee, TableSorting.employees())));
    }

    @FXML
    private void onNew() {
        EmployeeFormController controller = modalStageOpener.openAndWait(
                FORM_FXML, "employee.dialog.new", table.getScene().getWindow());
        if (controller.isSaved()) {
            refresh();
        }
    }

    @FXML
    private void onEdit() {
        Employee selected = selectedEmployee();
        if (selected == null) {
            return;
        }
        EmployeeFormController controller = modalStageOpener.openAndWait(
                FORM_FXML, "employee.dialog.edit", table.getScene().getWindow(),
                c -> c.editExisting(selected));
        if (controller.isSaved()) {
            refresh();
        }
    }

    @FXML
    private void onToggleActive() {
        Employee selected = selectedEmployee();
        if (selected == null) {
            return;
        }
        employeeService.setActive(selected.getId(), !selected.isActive());
        refresh();
    }

    @FXML
    private void onDelete() {
        Employee selected = selectedEmployee();
        if (selected == null) {
            return;
        }
        if (!DialogUtil.confirm("employee.confirm.delete")) {
            return;
        }
        try {
            employeeService.delete(selected.getId());
            refresh();
        } catch (ReferencedEntityException ex) {
            offerDeactivation(selected, ex);
        }
    }

    /** The highlighted row's employee, complaining once if nothing is picked. */
    private Employee selectedEmployee() {
        EmployeeAccount selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogUtil.showErrorMessage("error.selection.required");
            return null;
        }
        return selected.employee();
    }

    /** An employee with attendance cannot be deleted; an active one can be retired instead. */
    private void offerDeactivation(Employee employee, ReferencedEntityException ex) {
        if (!employee.isActive()) {
            DialogUtil.showError(ex);
            return;
        }
        if (DialogUtil.confirm("employee.delete.offerDeactivate", ex.getReferenceCount())) {
            employeeService.setActive(employee.getId(), false);
            refresh();
        }
    }
}
