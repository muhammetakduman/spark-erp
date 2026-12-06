package com.electrician.tracker.ui.controller.employee;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.dto.employee.PaymentOverview;
import com.electrician.tracker.dto.employee.AttendanceMatrix;
import com.electrician.tracker.dto.employee.EmployeePaymentLine;
import com.electrician.tracker.dto.employee.EmployeeAttendanceReport;
import com.electrician.tracker.dto.employee.EmployeeJobAttendance;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.service.employee.AttendanceService;
import com.electrician.tracker.domain.employee.PaymentKind;
import com.electrician.tracker.service.employee.EmployeePaymentService;
import com.electrician.tracker.service.employee.EmployeeService;
import com.electrician.tracker.service.report.ReportService;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.ui.util.dialog.DeleteConfirmation;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.dialog.ModalStageOpener;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.navigation.ViewPaths;
import com.electrician.tracker.ui.util.table.TableSorting;
import com.electrician.tracker.ui.util.theme.TouchMetrics;
import com.electrician.tracker.ui.util.task.TaskRunner;
import com.electrician.tracker.ui.util.view.FigureBreakdown;
import com.electrician.tracker.ui.util.view.StatBoxes;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * "Personel Puantaj Detayı": what one man worked in a date range and what he
 * is owed for it, a calendar of everybody's days, and — across every job —
 * who has been handed how much in advances.
 *
 * <p>The screen used to answer only the first half of the question. It said
 * how many days a man worked and what that earned, and stopped there, so the
 * figure it showed was not the figure that gets paid out: an advance already
 * handed over is part of that wage. Three figures now sit at the top of the
 * tab — earned, taken, still to pay — and the last of them is the one that
 * matters at the end of the month.
 *
 * <p>"Kime ne kadar avans verdim" is a question about people, not about one
 * site, so it has a tab of its own: a line per man and under it every advance
 * with its date, its job and its note. Advances are money, so that tab exists
 * only for a user who may see money.
 */
@Component
@Scope("prototype")
public class EmployeeAttendanceController {

    private static final DateTimeFormatter DAY_HEADER = DateTimeFormatter.ofPattern("dd");
    private static final DateTimeFormatter WEEKDAY_HEADER =
            DateTimeFormatter.ofPattern("EEE", Bicimlendirici.TURKISH);
    private static final int SHORT_NAME_LENGTH = 10;
    private static final String ELLIPSIS = "…";
    private static final double ROW_HEIGHT = 30;
    private static final double HEADER_HEIGHT = 42;
    private static final double MAX_TABLE_HEIGHT = 420;
    private static final double JOB_COLUMN_WIDTH = 280;
    private static final double NAME_COLUMN_WIDTH = 200;
    private static final double NOTE_COLUMN_WIDTH = 260;
    private static final double DATE_COLUMN_WIDTH = 110;
    private static final double DAYS_COLUMN_WIDTH = 90;
    /** Six figures and a currency symbol do not fit JavaFX's 80-pixel default. */
    private static final double MONEY_COLUMN_WIDTH = 130;
    private static final double BADGE_SPACING = 8;

    private final AttendanceService attendanceService;
    private final EmployeePaymentService paymentService;
    private final EmployeeService employeeService;
    private final ReportService reportService;
    private final AccessControl accessControl;
    private final ModalStageOpener modalStageOpener;
    private final TaskRunner taskRunner;

    @FXML
    private ComboBox<Employee> employeeComboBox;
    @FXML
    private DatePicker fromDatePicker;
    @FXML
    private DatePicker toDatePicker;
    @FXML
    private ProgressIndicator loadingIndicator;
    @FXML
    private TabPane tabPane;
    @FXML
    private VBox employeeStatHolder;
    @FXML
    private Label employeeWarning;
    @FXML
    private TableView<EmployeeJobAttendance> jobTable;
    @FXML
    private GridPane matrixGrid;
    @FXML
    private Tab advanceTab;
    @FXML
    private VBox advanceStatHolder;
    @FXML
    private Label advanceWarning;
    @FXML
    private TableView<EmployeeWageSummary> advanceEmployeeTable;
    @FXML
    private TableView<EmployeePaymentLine> advanceTable;
    @FXML
    private javafx.scene.control.Button deleteAdvanceButton;

    public EmployeeAttendanceController(AttendanceService attendanceService,
            EmployeePaymentService paymentService, EmployeeService employeeService,
            ReportService reportService, AccessControl accessControl, ModalStageOpener modalStageOpener,
            TaskRunner taskRunner) {
        this.attendanceService = attendanceService;
        this.paymentService = paymentService;
        this.employeeService = employeeService;
        this.reportService = reportService;
        this.accessControl = accessControl;
        this.modalStageOpener = modalStageOpener;
        this.taskRunner = taskRunner;
    }

    /** Pre-selects an employee, e.g. when opened from the employee list. */
    /** The range totals last loaded, so the dialog can say where a man stands. */
    private PaymentOverview lastOverview = PaymentOverview.empty();

    public void selectEmployee(Long employeeId) {
        employeeComboBox.getItems().stream()
                .filter(e -> e.getId().equals(employeeId))
                .findFirst()
                .ifPresent(employeeComboBox::setValue);
    }

    @FXML
    private void initialize() {
        YearMonth thisMonth = YearMonth.now();
        fromDatePicker.setValue(thisMonth.atDay(1));
        toDatePicker.setValue(thisMonth.atEndOfMonth());
        setUpEmployeeCombo();
        setUpJobTable();
        if (accessControl.canViewFinancials()) {
            setUpAdvanceTables();
        } else {
            tabPane.getTabs().remove(advanceTab);
        }
        employeeComboBox.valueProperty().addListener((obs, o, n) -> refresh());
        fromDatePicker.valueProperty().addListener((obs, o, n) -> refresh());
        toDatePicker.valueProperty().addListener((obs, o, n) -> refresh());
        if (!employeeComboBox.getItems().isEmpty()) {
            employeeComboBox.setValue(employeeComboBox.getItems().get(0));
        } else {
            refresh();
        }
    }

    private void setUpEmployeeCombo() {
        List<Employee> employees = employeeService.findAll().stream()
                .sorted(TableSorting.employees())
                .toList();
        employeeComboBox.getItems().setAll(employees);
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
    }

    private void refresh() {
        LocalDate from = fromDatePicker.getValue();
        LocalDate to = toDatePicker.getValue();
        if (from == null || to == null) {
            return;
        }
        if (to.isBefore(from)) {
            DialogUtil.showErrorMessage("error.attendance.range.endBeforeStart");
            return;
        }
        Employee employee = employeeComboBox.getValue();
        taskRunner.run(() -> new ScreenData(
                        employee == null ? null : attendanceService.reportForEmployee(employee.getId(), from, to),
                        attendanceService.matrix(from, to),
                        attendanceService.advanceOverview(from, to)),
                this::show, loadingIndicator, tabPane);
    }

    private void show(ScreenData data) {
        showEmployee(data.report());
        showMatrix(data.matrix());
        if (accessControl.canViewFinancials()) {
            showAdvances(data.advances());
        }
    }

    // ---- One employee -------------------------------------------------------

    private void showEmployee(EmployeeAttendanceReport report) {
        if (report == null) {
            employeeStatHolder.getChildren().clear();
            jobTable.getItems().clear();
            warn(employeeWarning, null);
            return;
        }
        replaceRow(employeeStatHolder, employeeBoxes(report));
        jobTable.getItems().setAll(report.jobs());
        fitHeight(jobTable, report.jobs().size());
        warn(employeeWarning, report.isAdvancedPastEarnings()
                ? DialogUtil.message("advance.warning.employeeOverdrawn",
                        Bicimlendirici.money(report.remainingPayment().negate()))
                : null);
    }

    /**
     * Days, earned, taken and still to pay. The last is the one that is
     * actually handed over, so it carries the warning colour when it has gone
     * negative — more paid out than worked for.
     */
    private List<VBox> employeeBoxes(EmployeeAttendanceReport report) {
        List<VBox> boxes = new ArrayList<>();
        boxes.add(StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.days"),
                Bicimlendirici.daysWithUnit(report.dayCount()), null));
        if (report.totalWage() == null) {
            return boxes;
        }
        boxes.add(StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.earned"),
                Bicimlendirici.money(report.totalWage()),
                FigureBreakdown.of("breakdown.earned.title")
                        .result("breakdown.line.wages", report.totalWage(),
                                Bicimlendirici.quantity(report.dayCount()))
                        .note("breakdown.earned.note")));
        BigDecimal advance = report.advanceTotal() == null ? BigDecimal.ZERO : report.advanceTotal();
        boxes.add(StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.advance"),
                Bicimlendirici.money(advance),
                FigureBreakdown.of("breakdown.advanceTotal.title")
                        .result("breakdown.line.advance", advance)
                        .note("breakdown.advanceTotal.note")));
        BigDecimal wagePaid = report.wagePaidTotal() == null ? BigDecimal.ZERO : report.wagePaidTotal();
        boxes.add(StatBoxes.compactBox(DialogUtil.message("payment.field.wagePaid"),
                Bicimlendirici.money(wagePaid),
                FigureBreakdown.of("breakdown.wagePaid.title")
                        .result("breakdown.line.wagePaid", wagePaid)
                        .note("breakdown.wagePaid.note")));
        VBox remaining = StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.remaining"),
                Bicimlendirici.money(report.remainingPayment()),
                FigureBreakdown.of("breakdown.remainingPayment.title")
                        .first("breakdown.line.wages", report.totalWage(),
                                Bicimlendirici.quantity(report.dayCount()))
                        .minus("breakdown.line.advance", advance)
                        .minus("breakdown.line.wagePaid", wagePaid)
                        .result("breakdown.line.remainingPayment", report.remainingPayment())
                        .note("breakdown.remainingPayment.note"));
        remaining.getStyleClass().add(report.isAdvancedPastEarnings() ? "stat-box-due" : "stat-box-ok");
        boxes.add(remaining);
        return boxes;
    }

    private void setUpJobTable() {
        List<TableColumn<EmployeeJobAttendance, ?>> columns = new ArrayList<>();
        TableColumn<EmployeeJobAttendance, EmployeeJobAttendance> job =
                new TableColumn<>(DialogUtil.message("employeeAttendance.field.job"));
        job.setCellValueFactory(d -> new javafx.beans.property.SimpleObjectProperty<>(d.getValue()));
        job.setCellFactory(ignored -> new JobCell());
        job.setComparator(java.util.Comparator.comparing(EmployeeJobAttendance::jobLabel,
                TableSorting.turkishText()));
        job.setPrefWidth(JOB_COLUMN_WIDTH);
        TableColumn<EmployeeJobAttendance, BigDecimal> days =
                new TableColumn<>(DialogUtil.message("attendance.field.dayCount"));
        TableSorting.number(days, EmployeeJobAttendance::dayCount, Bicimlendirici::days);
        days.setPrefWidth(DAYS_COLUMN_WIDTH);
        columns.addAll(List.of(job, days));
        if (accessControl.canViewFinancials()) {
            TableColumn<EmployeeJobAttendance, BigDecimal> earned =
                    new TableColumn<>(DialogUtil.message("employeeAttendance.stat.earned"));
            TableSorting.money(earned, EmployeeJobAttendance::totalWage);
            earned.setPrefWidth(MONEY_COLUMN_WIDTH);
            columns.add(earned);
        }
        TableColumn<EmployeeJobAttendance, String> worked =
                new TableColumn<>(DialogUtil.message("attendance.field.workedDays"));
        TableSorting.text(worked, j -> Bicimlendirici.workedDays(j.days()));
        columns.add(worked);
        // On a tablet the money has to fit; the dates are in the calendar tab.
        TouchMetrics.hideSecondaryOnTouch(worked);
        jobTable.getColumns().setAll(columns);
        jobTable.setPlaceholder(new Label(DialogUtil.message("attendance.empty")));
    }

    /** "ŞANTİYE  Çamlık İnşaat – A Blok", or the advance-only badge when he has no days there. */
    private static final class JobCell
            extends javafx.scene.control.TableCell<EmployeeJobAttendance, EmployeeJobAttendance> {
        @Override
        protected void updateItem(EmployeeJobAttendance item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            boolean site = item.jobType() == JobType.SITE;
            Label badge = badge(DialogUtil.message(site
                    ? "employeeAttendance.badge.site" : "employeeAttendance.badge.service"),
                    site ? "badge-site" : "badge-service");
            Label name = new Label(item.jobLabel());
            HBox row = new HBox(BADGE_SPACING, badge, name);
            row.setAlignment(Pos.CENTER_LEFT);
            setGraphic(row);
            setText(null);
        }
    }

    // ---- Advances across every job -----------------------------------------

    private void showAdvances(PaymentOverview overview) {
        lastOverview = overview;
        replaceRow(advanceStatHolder, advanceBoxes(overview));
        advanceEmployeeTable.getItems().setAll(overview.employees());
        fitHeight(advanceEmployeeTable, overview.employees().size());
        advanceTable.getItems().setAll(overview.payments());
        fitHeight(advanceTable, overview.payments().size());
        warn(advanceWarning, overview.hasOverdrawnEmployee()
                ? DialogUtil.message("advance.warning.someoneOverdrawn") : null);
    }

    private List<VBox> advanceBoxes(PaymentOverview overview) {
        BigDecimal advance = overview.totalAdvance() == null ? BigDecimal.ZERO : overview.totalAdvance();
        BigDecimal wagePaid = overview.totalWagePaid() == null ? BigDecimal.ZERO : overview.totalWagePaid();
        BigDecimal earned = overview.totalWage() == null ? BigDecimal.ZERO : overview.totalWage();
        List<VBox> boxes = new ArrayList<>();
        boxes.add(StatBoxes.compactBox(DialogUtil.message("advance.stat.people"),
                String.valueOf(overview.payments().stream().map(EmployeePaymentLine::employeeId).distinct().count()),
                null));
        boxes.add(StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.earned"),
                Bicimlendirici.money(earned),
                FigureBreakdown.of("breakdown.earned.title")
                        .result("breakdown.line.earnedInRange", earned)
                        .note("breakdown.earned.rangeNote")));
        boxes.add(StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.advance"),
                Bicimlendirici.money(advance),
                FigureBreakdown.of("breakdown.advanceTotal.title")
                        .result("breakdown.line.advance", advance)
                        .note("breakdown.advanceTotal.note")));
        boxes.add(StatBoxes.compactBox(DialogUtil.message("payment.field.wagePaid"),
                Bicimlendirici.money(wagePaid),
                FigureBreakdown.of("breakdown.wagePaid.title")
                        .result("breakdown.line.wagePaid", wagePaid)
                        .note("breakdown.wagePaid.note")));
        VBox remaining = StatBoxes.compactBox(DialogUtil.message("employeeAttendance.stat.remaining"),
                Bicimlendirici.money(overview.totalRemaining()),
                FigureBreakdown.of("breakdown.remainingPayment.title")
                        .first("breakdown.line.wages", earned)
                        .minus("breakdown.line.advance", advance)
                        .minus("breakdown.line.wagePaid", wagePaid)
                        .result("breakdown.line.remainingPayment", overview.totalRemaining())
                        .note("breakdown.remainingPayment.note"));
        remaining.getStyleClass().add("stat-box-ok");
        boxes.add(remaining);
        return boxes;
    }

    private void setUpAdvanceTables() {
        TableColumn<EmployeeWageSummary, String> person =
                new TableColumn<>(DialogUtil.message("attendance.field.employee"));
        TableSorting.text(person, s -> s.employeeName()
                + (s.master() ? " (" + DialogUtil.message("employee.field.master") + ")" : ""));
        person.setPrefWidth(NAME_COLUMN_WIDTH);
        TableColumn<EmployeeWageSummary, BigDecimal> personDays =
                new TableColumn<>(DialogUtil.message("attendance.field.dayCount"));
        TableSorting.number(personDays, EmployeeWageSummary::dayCount, Bicimlendirici::days);
        personDays.setPrefWidth(DAYS_COLUMN_WIDTH);
        TableColumn<EmployeeWageSummary, BigDecimal> personEarned =
                new TableColumn<>(DialogUtil.message("employeeAttendance.stat.earned"));
        personEarned.setPrefWidth(MONEY_COLUMN_WIDTH);
        TableSorting.money(personEarned, EmployeeWageSummary::totalWage);
        TableColumn<EmployeeWageSummary, BigDecimal> personAdvance =
                new TableColumn<>(DialogUtil.message("attendance.field.advance"));
        personAdvance.setPrefWidth(MONEY_COLUMN_WIDTH);
        TableSorting.money(personAdvance, EmployeeWageSummary::advanceTotal);
        TableColumn<EmployeeWageSummary, BigDecimal> personPaid =
                new TableColumn<>(DialogUtil.message("payment.field.wagePaid"));
        personPaid.setPrefWidth(MONEY_COLUMN_WIDTH);
        TableSorting.money(personPaid, EmployeeWageSummary::wagePaidTotal);
        TableColumn<EmployeeWageSummary, BigDecimal> personRemaining =
                new TableColumn<>(DialogUtil.message("attendance.field.remainingPayment"));
        personRemaining.setPrefWidth(MONEY_COLUMN_WIDTH);
        TableSorting.money(personRemaining, EmployeeWageSummary::remainingPayment);
        advanceEmployeeTable.getColumns().setAll(List.of(person, personDays, personEarned, personAdvance,
                personPaid, personRemaining));
        advanceEmployeeTable.setPlaceholder(new Label(DialogUtil.message("advance.empty.range")));
        advanceEmployeeTable.setRowFactory(ignored -> new javafx.scene.control.TableRow<>() {
            @Override
            protected void updateItem(EmployeeWageSummary item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("table-row-due");
                if (!empty && item != null && item.isAdvancedPastEarnings()) {
                    getStyleClass().add("table-row-due");
                }
            }
        });

        TableColumn<EmployeePaymentLine, LocalDate> date =
                new TableColumn<>(DialogUtil.message("advance.field.date"));
        TableSorting.date(date, EmployeePaymentLine::date);
        date.setPrefWidth(DATE_COLUMN_WIDTH);
        TableColumn<EmployeePaymentLine, String> who =
                new TableColumn<>(DialogUtil.message("advance.field.employee"));
        TableSorting.text(who, EmployeePaymentLine::employeeName);
        who.setPrefWidth(NAME_COLUMN_WIDTH);
        TableColumn<EmployeePaymentLine, String> kind =
                new TableColumn<>(DialogUtil.message("payment.field.kind"));
        TableSorting.text(kind, line -> DialogUtil.message(line.isAdvance()
                ? "payment.kind.advance" : "payment.kind.wage"));
        kind.setPrefWidth(DAYS_COLUMN_WIDTH + 40);
        TableColumn<EmployeePaymentLine, BigDecimal> amount =
                new TableColumn<>(DialogUtil.message("advance.field.amount"));
        TableSorting.money(amount, EmployeePaymentLine::amount);
        amount.setPrefWidth(MONEY_COLUMN_WIDTH);
        TableColumn<EmployeePaymentLine, String> note =
                new TableColumn<>(DialogUtil.message("advance.field.note"));
        TableSorting.text(note, EmployeePaymentLine::note);
        note.setPrefWidth(NOTE_COLUMN_WIDTH);
        advanceTable.getColumns().setAll(List.of(date, who, kind, amount, note));
        advanceTable.setPlaceholder(new Label(DialogUtil.message("advance.empty.range")));
        advanceTable.setTooltip(new Tooltip(DialogUtil.message("advance.rows.tooltip")));
        advanceTable.setRowFactory(ignored -> {
            javafx.scene.control.TableRow<EmployeePaymentLine> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    editAdvance(row.getItem());
                }
            });
            return row;
        });
        deleteAdvanceButton.setVisible(accessControl.isAdmin());
        deleteAdvanceButton.setManaged(accessControl.isAdmin());
    }

    // ---- Giving, changing and taking back an advance ------------------------

    @FXML
    private void onAddAdvance() {
        openNew(PaymentKind.ADVANCE, "advance.dialog.new");
    }

    @FXML
    private void onPayWages() {
        openNew(PaymentKind.WAGE, "payment.dialog.new");
    }

    private void openNew(PaymentKind kind, String titleKey) {
        EmployeePaymentDialogController controller = modalStageOpener.openAndWait(
                ViewPaths.EMPLOYEE_PAYMENT_DIALOG, titleKey, tabPane.getScene().getWindow(),
                c -> {
                    c.setContext(lastOverview.employees());
                    c.setKind(kind);
                });
        if (controller.isSaved()) {
            refresh();
        }
    }

    @FXML
    private void onEditAdvance() {
        EmployeePaymentLine selected = advanceTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogUtil.showErrorMessage("error.selection.required");
            return;
        }
        editAdvance(selected);
    }

    private void editAdvance(EmployeePaymentLine line) {
        EmployeePaymentDialogController controller = modalStageOpener.openAndWait(ViewPaths.EMPLOYEE_PAYMENT_DIALOG,
                "payment.dialog.edit", tabPane.getScene().getWindow(),
                c -> c.editExisting(line, lastOverview.employees()));
        if (controller.isSaved()) {
            refresh();
        }
    }

    @FXML
    private void onDeleteAdvance() {
        EmployeePaymentLine selected = advanceTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogUtil.showErrorMessage("error.selection.required");
            return;
        }
        String description = DialogUtil.message("delete.single.advance", selected.employeeName(),
                Bicimlendirici.date(selected.date()), Bicimlendirici.money(selected.amount()));
        if (!DeleteConfirmation.confirmSingle(description)) {
            return;
        }
        try {
            paymentService.delete(selected.id());
        } catch (RuntimeException ex) {
            DialogUtil.showError(ex);
            return;
        }
        refresh();
    }

    // ---- Shared -------------------------------------------------------------

    /**
     * Puts a fresh stat strip in its holder. The strip itself is the node
     * StatBoxes built, not a copy of its children: it carries a width
     * listener that refolds the boxes, and that listener only survives while
     * the node it was attached to is the one on screen.
     */
    private static void replaceRow(VBox holder, List<VBox> boxes) {
        holder.getChildren().setAll(StatBoxes.row(boxes));
    }

    private static void warn(Label label, String text) {
        label.setText(text == null ? "" : text);
        label.setVisible(text != null);
        label.setManaged(text != null);
    }

    private static Label badge(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("badge", styleClass);
        label.setMinWidth(Label.USE_PREF_SIZE);
        return label;
    }

    private static void fitHeight(TableView<?> table, int rowCount) {
        table.setPrefHeight(Math.min(MAX_TABLE_HEIGHT, TouchMetrics.headerHeight(HEADER_HEIGHT)
                + Math.max(rowCount, 1) * TouchMetrics.rowHeight(ROW_HEIGHT)));
    }

    // ---- Calendar -----------------------------------------------------------

    private void showMatrix(AttendanceMatrix matrix) {
        matrixGrid.getChildren().clear();
        matrixGrid.add(headerCell(DialogUtil.message("attendance.field.employee")), 0, 0);
        for (int col = 0; col < matrix.dates().size(); col++) {
            LocalDate date = matrix.dates().get(col);
            matrixGrid.add(headerCell(date.format(DAY_HEADER) + "\n" + date.format(WEEKDAY_HEADER)), col + 1, 0);
        }
        for (int row = 0; row < matrix.rows().size(); row++) {
            AttendanceMatrix.Row employeeRow = matrix.rows().get(row);
            Label name = new Label(employeeRow.employeeName());
            name.getStyleClass().addAll("matrix-cell", "matrix-name");
            matrixGrid.add(name, 0, row + 1);
            for (int col = 0; col < matrix.dates().size(); col++) {
                List<AttendanceMatrix.Cell> cells = employeeRow.cells()
                        .getOrDefault(matrix.dates().get(col), List.of());
                matrixGrid.add(matrixCell(cells), col + 1, row + 1);
            }
        }
    }

    private static Label headerCell(String text) {
        Label label = new Label(text);
        label.getStyleClass().addAll("matrix-cell", "matrix-header");
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    private static Node matrixCell(List<AttendanceMatrix.Cell> cells) {
        VBox box = new VBox(2);
        box.getStyleClass().add("matrix-cell");
        for (AttendanceMatrix.Cell cell : cells) {
            Label jobLabel = new Label(shorten(cell.jobShortName()));
            jobLabel.setTooltip(new Tooltip(cell.jobShortName()));
            if (Bicimlendirici.isHalfDay(cell.dayFactor())) {
                Label half = new Label("½");
                half.getStyleClass().add("half-day-badge");
                HBox line = new HBox(3, jobLabel, half);
                line.setAlignment(Pos.CENTER_LEFT);
                box.getChildren().add(line);
            } else {
                box.getChildren().add(jobLabel);
            }
        }
        if (!cells.isEmpty()) {
            box.getStyleClass().add("matrix-cell-filled");
        }
        return box;
    }

    private static String shorten(String text) {
        return text.length() <= SHORT_NAME_LENGTH ? text : text.substring(0, SHORT_NAME_LENGTH) + ELLIPSIS;
    }

    // ---- Export -------------------------------------------------------------

    @FXML
    private void onExportExcel() {
        LocalDate from = fromDatePicker.getValue();
        LocalDate to = toDatePicker.getValue();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(DialogUtil.message("employeeAttendance.export.title"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
        chooser.setInitialFileName(DialogUtil.message("employeeAttendance.export.fileName") + ".xlsx");
        File selected = chooser.showSaveDialog(tabPane.getScene().getWindow());
        if (selected == null) {
            return;
        }
        try {
            reportService.exportAttendanceMatrix(from, to, selected.toPath());
            DialogUtil.showInfo("employeeAttendance.export.success");
        } catch (RuntimeException ex) {
            DialogUtil.showError(ex);
        }
    }

    private record ScreenData(EmployeeAttendanceReport report, AttendanceMatrix matrix, PaymentOverview advances) {
    }
}
