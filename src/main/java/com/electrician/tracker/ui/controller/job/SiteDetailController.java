package com.electrician.tracker.ui.controller.job;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.electrician.tracker.domain.customer.Customer;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobStatus;
import com.electrician.tracker.domain.job.Payment;
import com.electrician.tracker.domain.material.MaterialItem;
import com.electrician.tracker.dto.job.JobDetail;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.dto.quote.QuoteLink;
import com.electrician.tracker.service.employee.AttendanceService;
import com.electrician.tracker.service.employee.EmployeeAdvanceService;
import com.electrician.tracker.service.job.JobService;
import com.electrician.tracker.service.job.JobSummaryService;
import com.electrician.tracker.service.job.PaymentService;
import com.electrician.tracker.service.material.MaterialService;
import com.electrician.tracker.service.quote.QuoteService;
import com.electrician.tracker.service.report.ReportService;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.ui.controller.dailyjob.DailyJobFormController;
import com.electrician.tracker.ui.controller.employee.AdvanceDialogController;
import com.electrician.tracker.ui.controller.employee.AttendanceEntryController;
import com.electrician.tracker.ui.controller.quote.QuoteFormController;
import com.electrician.tracker.ui.util.dialog.DeleteConfirmation;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.dialog.ModalStageOpener;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.format.EnumLabels;
import com.electrician.tracker.ui.util.navigation.JobNavigator;
import com.electrician.tracker.ui.util.navigation.ViewPaths;
import com.electrician.tracker.ui.util.task.TaskRunner;
import com.electrician.tracker.ui.util.theme.AppIcon;
import com.electrician.tracker.ui.util.theme.IconSize;
import com.electrician.tracker.ui.util.theme.Icons;
import com.electrician.tracker.ui.util.view.JobAttendancePane;
import com.electrician.tracker.ui.util.view.JobMaterialPane;
import com.electrician.tracker.ui.util.view.JobPaymentPane;
import com.electrician.tracker.ui.util.view.PendingJobsBadge;
import com.electrician.tracker.ui.util.view.StatBoxes;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * One site, filling the window.
 *
 * <p>Sites used to live in an accordion: the list stayed on screen and a
 * site's detail unfolded inside one strip of it, which left the materials,
 * the attendance sheet and the payments competing for a few hundred pixels.
 * A site is a thing you sit with — adding a day's material, checking what the
 * crew is owed — so it gets the whole window, and the list is what you pass
 * through to reach it.
 *
 * <p>The header carries the name, the status and what is still owed, and does
 * not scroll: on a tablet those are the three things you look up while your
 * thumb is somewhere in the middle of a long material list.
 */
@Component
@Scope("prototype")
public class SiteDetailController {

    private static final double ACTION_SPACING = 10;
    private static final double CONTENT_SPACING = 14;

    private final JobSummaryService jobSummaryService;
    private final JobService jobService;
    private final ReportService reportService;
    private final QuoteService quoteService;
    private final AccessControl accessControl;
    private final ModalStageOpener modalStageOpener;
    private final TaskRunner taskRunner;
    private final PendingJobsBadge pendingJobsBadge;
    private final JobNavigator jobNavigator;

    private final JobAttendancePane jobAttendancePane;
    private final JobMaterialPane jobMaterialPane;
    private final JobPaymentPane jobPaymentPane;

    @FXML
    private VBox detailContent;
    @FXML
    private Label titleLabel;
    @FXML
    private Label contactLabel;
    @FXML
    private Label statusLabel;
    @FXML
    private Label balanceLabel;
    @FXML
    private ProgressIndicator loadingIndicator;

    private Long jobId;
    private JobDetail detail;
    private QuoteLink quoteLink;
    private int selectedTabIndex;
    private String pendingFocusGroup;
    private boolean pendingFocusOnGroup;

    public SiteDetailController(JobSummaryService jobSummaryService, JobService jobService,
            ReportService reportService, QuoteService quoteService, AttendanceService attendanceService,
            EmployeeAdvanceService advanceService, MaterialService materialService, PaymentService paymentService,
            AccessControl accessControl, ModalStageOpener modalStageOpener, TaskRunner taskRunner,
            PendingJobsBadge pendingJobsBadge, JobNavigator jobNavigator) {
        this.jobSummaryService = jobSummaryService;
        this.jobService = jobService;
        this.reportService = reportService;
        this.quoteService = quoteService;
        this.accessControl = accessControl;
        this.modalStageOpener = modalStageOpener;
        this.taskRunner = taskRunner;
        this.pendingJobsBadge = pendingJobsBadge;
        this.jobNavigator = jobNavigator;
        this.jobAttendancePane = new JobAttendancePane(attendanceService, advanceService, accessControl,
                ignored -> refresh(), this::openAdvanceDialog, this::openEditAdvanceDialog);
        this.jobMaterialPane = new JobMaterialPane(materialService, accessControl, ignored -> refresh(),
                this::openEditMaterialDialog);
        this.jobPaymentPane = new JobPaymentPane(paymentService, ignored -> refresh(), this::openEditPaymentDialog);
    }

    /** The site to show; called before the screen is put on display. */
    public void showJob(Long jobId) {
        this.jobId = jobId;
        if (detailContent != null) {
            refresh();
        }
    }

    /** Opens straight on the materials tab with one group chosen ({@code null} = "Kategorisiz"). */
    public void showJobGroup(Long jobId, String groupName) {
        this.pendingFocusOnGroup = true;
        this.pendingFocusGroup = groupName;
        this.selectedTabIndex = 0;
        showJob(jobId);
    }

    @FXML
    private void initialize() {
        accessControl.requireAdmin();
        if (jobId != null) {
            refresh();
        }
    }

    @FXML
    private void onBack() {
        jobNavigator.showSites();
    }

    private void refresh() {
        if (jobId == null) {
            return;
        }
        taskRunner.run(() -> new PageData(jobSummaryService.loadJobDetail(jobId),
                        quoteService.findJobLinks().get(jobId)),
                this::onLoaded, loadingIndicator, detailContent);
    }

    private void onLoaded(PageData data) {
        this.detail = data.detail();
        this.quoteLink = data.quoteLink();
        if (pendingFocusOnGroup) {
            jobMaterialPane.selectGroup(jobId, pendingFocusGroup);
            pendingFocusOnGroup = false;
            pendingFocusGroup = null;
        }
        showHeader();
        showContent();
    }

    private void showHeader() {
        Job job = detail.job();
        JobSummary summary = detail.summary();
        titleLabel.setText(job.getCustomer().getName() + " – " + job.getName());
        statusLabel.setText(EnumLabels.label(job.getStatus()));
        statusLabel.getStyleClass().setAll("status-pill",
                job.getStatus() == JobStatus.ACTIVE ? "status-active" : "status-completed");
        contactLine(job).ifPresentOrElse(text -> {
            contactLabel.setText(text);
            contactLabel.setVisible(true);
            contactLabel.setManaged(true);
        }, () -> {
            contactLabel.setVisible(false);
            contactLabel.setManaged(false);
        });
        boolean money = summary.hasFinancials();
        balanceLabel.setVisible(money);
        balanceLabel.setManaged(money);
        if (money) {
            balanceLabel.setText(summary.isFullyPaid() ? DialogUtil.message("home.header.paid")
                    : DialogUtil.message("home.header.remaining", Bicimlendirici.money(summary.remaining())));
            balanceLabel.getStyleClass().setAll(summary.isFullyPaid() ? "header-paid" : "header-due");
        }
    }

    private void showContent() {
        Job job = detail.job();
        JobSummary summary = detail.summary();
        List<Node> children = new ArrayList<>();
        quoteLinkLine().ifPresent(children::add);
        children.add(buildActions(job));
        children.add(StatBoxes.jobRow(summary));
        foreignCurrencyNote(summary).ifPresent(children::add);
        children.add(buildTabs(job, summary));
        detailContent.getChildren().setAll(children);
        detailContent.setSpacing(CONTENT_SPACING);
    }

    /** "Tel: 0532 … · Adres: …"; nothing when the customer has neither. */
    private static Optional<String> contactLine(Job job) {
        Customer customer = job.getCustomer();
        List<String> parts = new ArrayList<>();
        if (customer.getPhone() != null && !customer.getPhone().isBlank()) {
            parts.add(DialogUtil.message("home.pane.phone", customer.getPhone()));
        }
        if (customer.getAddress() != null && !customer.getAddress().isBlank()) {
            parts.add(DialogUtil.message("home.pane.customerAddress", customer.getAddress()));
        }
        return parts.isEmpty() ? Optional.empty() : Optional.of(String.join(" · ", parts));
    }

    /** "Bu iş 2026/0001 numaralı tekliften oluşturuldu" with a link to the quote. */
    private Optional<Node> quoteLinkLine() {
        if (quoteLink == null) {
            return Optional.empty();
        }
        Hyperlink hyperlink = new Hyperlink(DialogUtil.message("job.fromQuote", quoteLink.quoteNo()));
        hyperlink.getStyleClass().add("quote-link");
        hyperlink.setOnAction(e -> modalStageOpener.<QuoteFormController>openAndWait(ViewPaths.QUOTE_FORM,
                "quote.dialog.edit", window(), form -> form.editExisting(quoteLink.quoteId())));
        return Optional.of(hyperlink);
    }

    /** "3 kalem dövizle alınmış, TL karşılıkları alış tarihindeki kurla hesaplanmıştır." */
    private static Optional<Node> foreignCurrencyNote(JobSummary summary) {
        if (summary.foreignCurrencyLineCount() == 0) {
            return Optional.empty();
        }
        Label note = new Label(DialogUtil.message("site.foreignCurrencyNote", summary.foreignCurrencyLineCount()),
                Icons.of(AppIcon.CURRENCY, IconSize.BUTTON));
        note.getStyleClass().add("info-strip");
        note.setWrapText(true);
        note.setMaxWidth(Double.MAX_VALUE);
        return Optional.of(note);
    }

    /**
     * The things done on a site, as buttons big enough for a fingertip. They
     * wrap onto a second line rather than shrinking, because a half-width
     * button on a tablet is a mis-tap waiting to happen.
     */
    private FlowPane buildActions(Job job) {
        List<Node> actions = new ArrayList<>(List.of(
                Icons.button(AppIcon.ADD, "jobDetail.action.addMaterial", () -> openMaterialDialog(job))));
        if (accessControl.canViewFinancials()) {
            actions.add(Icons.button(AppIcon.PAYMENT, "jobDetail.action.addPayment", () -> openPaymentDialog(job)));
        }
        actions.add(Icons.button(AppIcon.ATTENDANCE, "jobDetail.action.addAttendance",
                () -> openAttendanceDialog(job)));
        actions.add(Icons.button(AppIcon.PLAN_DAY, "dailyJob.action.planForSite", () -> planDayForSite(job)));
        actions.add(Icons.button(AppIcon.PDF, "home.action.exportPdf", () -> exportJobPdf(job)));
        actions.add(moreMenu(job));
        FlowPane box = new FlowPane(ACTION_SPACING, ACTION_SPACING, actions.toArray(Node[]::new));
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().addAll("pane-actions", "touch-actions");
        return box;
    }

    private MenuButton moreMenu(Job job) {
        MenuButton more = new MenuButton(DialogUtil.message("action.more"));
        more.getStyleClass().add("more-button");
        more.getItems().add(Icons.decorate(menuItem("home.action.editSite", () -> openEditSiteForm(job)),
                AppIcon.EDIT));
        if (accessControl.isAdmin()) {
            more.getItems().add(Icons.decorate(menuItem("home.action.deleteSite", () -> deleteSite(job)),
                    AppIcon.DELETE));
        }
        return more;
    }

    private TabPane buildTabs(Job job, JobSummary summary) {
        List<MaterialItem> materials = detail.materials();
        TabPane tabs = new TabPane(
                new Tab(DialogUtil.message("jobDetail.tab.materials.title", materials.size()),
                        jobMaterialPane.build(job.getId(), materials)),
                new Tab(JobAttendancePane.tabTitle(summary),
                        jobAttendancePane.build(job, summary, detail.attendances(), detail.advances())));
        if (accessControl.canViewFinancials()) {
            List<Payment> payments = detail.payments();
            tabs.getTabs().add(new Tab(DialogUtil.message("jobDetail.tab.payments.title", payments.size()),
                    jobPaymentPane.build(job.getId(), payments)));
        }
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("detail-tabs");
        tabs.getSelectionModel().select(Math.min(selectedTabIndex, tabs.getTabs().size() - 1));
        tabs.getSelectionModel().selectedIndexProperty().addListener((obs, o, n) -> selectedTabIndex = n.intValue());
        return tabs;
    }

    // ---- Actions --------------------------------------------------------------

    /** "Bu şantiyeye gün planla": the daily job form, already linked to this site. */
    private void planDayForSite(Job job) {
        DailyJobFormController form = modalStageOpener.openAndWait(ViewPaths.DAILY_JOB_FORM,
                "dailyJob.dialog.new", window(), controller -> controller.startForJob(job.getId()));
        if (form.isSaved()) {
            pendingJobsBadge.refresh();
            DialogUtil.showInfo("dailyJob.plannedForSite");
        }
    }

    private void openEditSiteForm(Job job) {
        JobFormController controller = modalStageOpener.openAndWait(ViewPaths.JOB_FORM, "job.dialog.edit", window(),
                c -> c.editExisting(job));
        if (controller.isSaved()) {
            refresh();
        }
    }

    /** Deleting the site leaves nothing to show, so the list is where we land. */
    private void deleteSite(Job job) {
        try {
            if (!DeleteConfirmation.confirmJob(jobService.deletionImpact(job.getId()))) {
                return;
            }
            jobService.delete(job.getId());
        } catch (RuntimeException ex) {
            DialogUtil.showError(ex);
            return;
        }
        jobNavigator.showSites();
    }

    private void openMaterialDialog(Job job) {
        MaterialDialogController controller = modalStageOpener.openAndWait(ViewPaths.MATERIAL_DIALOG,
                "jobDetail.dialog.addMaterial", window(), c -> c.setJob(job));
        if (controller.isAnyAdded()) {
            refresh();
        }
    }

    private void openEditMaterialDialog(MaterialItem item) {
        MaterialDialogController controller = modalStageOpener.openAndWait(ViewPaths.MATERIAL_DIALOG,
                "jobDetail.dialog.editMaterial", window(), c -> c.editExisting(item));
        if (controller.isAnyAdded()) {
            refresh();
        }
    }

    private void openAttendanceDialog(Job job) {
        AttendanceEntryController controller = modalStageOpener.openAndWait(ViewPaths.ATTENDANCE_DIALOG,
                "jobDetail.dialog.addAttendance", window(), c -> c.setJob(job));
        if (controller.isSaved()) {
            refresh();
        }
    }

    private void openAdvanceDialog(Job job) {
        AdvanceDialogController controller = modalStageOpener.openAndWait(ViewPaths.ADVANCE_DIALOG,
                "advance.dialog.new", window(),
                c -> c.setJob(job, detail.summary().employeeWageSummaries()));
        if (controller.isSaved()) {
            refresh();
        }
    }

    private void openEditAdvanceDialog(Job job, EmployeeAdvance advance) {
        AdvanceDialogController controller = modalStageOpener.openAndWait(ViewPaths.ADVANCE_DIALOG,
                "advance.dialog.edit", window(),
                c -> c.editExisting(advance, detail.summary().employeeWageSummaries()));
        if (controller.isSaved()) {
            refresh();
        }
    }

    private void openPaymentDialog(Job job) {
        PaymentDialogController controller = modalStageOpener.openAndWait(ViewPaths.PAYMENT_DIALOG,
                "jobDetail.dialog.addPayment", window(), c -> c.setJob(job));
        if (controller.isSaved()) {
            refresh();
        }
    }

    private void openEditPaymentDialog(Payment payment) {
        PaymentDialogController controller = modalStageOpener.openAndWait(ViewPaths.PAYMENT_DIALOG,
                "jobDetail.dialog.editPayment", window(), c -> c.editExisting(payment));
        if (controller.isSaved()) {
            refresh();
        }
    }

    private void exportJobPdf(Job job) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(DialogUtil.message("home.exportPdf.title"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));
        chooser.setInitialFileName(job.getName() + ".pdf");
        File selected = chooser.showSaveDialog(window());
        if (selected == null) {
            return;
        }
        taskRunner.run(() -> {
            reportService.generateJobPdf(job.getId(), selected.toPath());
            return selected;
        }, file -> DialogUtil.showInfo("home.exportPdf.success"), loadingIndicator, detailContent);
    }

    private javafx.stage.Window window() {
        return detailContent.getScene().getWindow();
    }

    private static MenuItem menuItem(String messageKey, Runnable action) {
        MenuItem item = new MenuItem(DialogUtil.message(messageKey));
        item.setOnAction(e -> action.run());
        return item;
    }

    /** One load: the site itself and the quote it came from, if any. */
    private record PageData(JobDetail detail, QuoteLink quoteLink) {
    }
}
