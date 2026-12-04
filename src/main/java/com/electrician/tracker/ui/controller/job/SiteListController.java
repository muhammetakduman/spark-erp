package com.electrician.tracker.ui.controller.job;

import java.util.ArrayList;
import java.util.List;

import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobStatus;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.dto.job.JobBoard;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.service.common.MetinKarsilastirici;
import com.electrician.tracker.service.job.JobLabels;
import com.electrician.tracker.service.job.JobService;
import com.electrician.tracker.service.job.JobSummaryService;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.ui.util.dialog.BulkDeleteFlow;
import com.electrician.tracker.ui.util.dialog.DialogUtil;
import com.electrician.tracker.ui.util.dialog.ModalStageOpener;
import com.electrician.tracker.ui.util.format.Bicimlendirici;
import com.electrician.tracker.ui.util.format.EnumLabels;
import com.electrician.tracker.ui.util.navigation.JobNavigator;
import com.electrician.tracker.ui.util.navigation.ViewPaths;
import com.electrician.tracker.ui.util.table.BulkSelection;
import com.electrician.tracker.ui.util.table.TableSorting;
import com.electrician.tracker.ui.util.task.TaskRunner;
import com.electrician.tracker.ui.util.theme.AppIcon;
import com.electrician.tracker.ui.util.theme.IconSize;
import com.electrician.tracker.ui.util.theme.Icons;
import com.electrician.tracker.ui.util.view.EmptyState;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

/**
 * The list of sites: one card each, and tapping a card opens that site on a
 * screen of its own ({@link SiteDetailController}).
 *
 * <p>The sites used to unfold in place, inside an accordion, which meant a
 * site's materials, crew and payments shared a strip of a page that was
 * mostly other sites' titles. The list is now only a way through to a site,
 * so a card says just enough to pick the right one — who it is for, whether
 * it is still running, what it was taken on for and what is owed — and the
 * work happens where there is room for it.
 *
 * <p>Cards are a finger tall and the whole card is the target, which is what
 * makes this usable on a tablet.
 */
@Component
public class SiteListController {

    private static final double CARD_SPACING = 14;
    private static final double FIGURE_SPACING = 18;

    private final JobSummaryService jobSummaryService;
    private final JobService jobService;
    private final AccessControl accessControl;
    private final ModalStageOpener modalStageOpener;
    private final TaskRunner taskRunner;
    private final JobNavigator jobNavigator;

    @FXML
    private VBox rootContent;
    @FXML
    private VBox siteCards;
    @FXML
    private TextField siteSearchField;
    @FXML
    private CheckBox activeOnlyCheckBox;
    @FXML
    private ProgressIndicator loadingIndicator;
    @FXML
    private StackPane emptyHolder;

    private JobBoard board;
    private List<Job> visibleSites = List.of();
    private BulkSelection<Job> selection;

    public SiteListController(JobSummaryService jobSummaryService, JobService jobService,
            AccessControl accessControl, ModalStageOpener modalStageOpener, TaskRunner taskRunner,
            JobNavigator jobNavigator) {
        this.jobSummaryService = jobSummaryService;
        this.jobService = jobService;
        this.accessControl = accessControl;
        this.modalStageOpener = modalStageOpener;
        this.taskRunner = taskRunner;
        this.jobNavigator = jobNavigator;
    }

    @FXML
    private void initialize() {
        accessControl.requireAdmin();
        board = null;
        selection = new BulkSelection<>(() -> visibleSites, Job::getId, this::deleteSelected);
        selection.placeAbove(siteCards);
        selection.installKeys(rootContent);
        siteSearchField.textProperty().addListener((obs, o, n) -> rebuildCards());
        activeOnlyCheckBox.selectedProperty().addListener((obs, o, n) -> rebuildCards());
        refreshAll();
    }

    private void refreshAll() {
        taskRunner.run(jobSummaryService::loadBoard, this::onLoaded, loadingIndicator, rootContent);
    }

    private void onLoaded(JobBoard loaded) {
        this.board = loaded;
        rebuildCards();
    }

    private void rebuildCards() {
        if (board == null) {
            return;
        }
        String search = MetinKarsilastirici.normalize(siteSearchField.getText());
        boolean activeOnly = activeOnlyCheckBox.isSelected();
        List<Job> sites = board.jobs().stream()
                .filter(job -> job.getType() == JobType.SITE)
                .filter(job -> !activeOnly || job.getStatus() == JobStatus.ACTIVE)
                .filter(job -> search.isEmpty()
                        || MetinKarsilastirici.normalize(job.getCustomer().getName()).contains(search)
                        || MetinKarsilastirici.normalize(job.getName()).contains(search))
                .sorted(TableSorting.sites())
                .toList();
        visibleSites = sites;
        selection.clear();
        siteCards.getChildren().setAll(sites.stream().map(this::buildCard).toList());
        showEmptyState(sites.isEmpty());
    }

    /** "Henüz şantiye eklenmemiş" with the new-site button, or "no match" while searching. */
    private void showEmptyState(boolean empty) {
        emptyHolder.setVisible(empty);
        emptyHolder.setManaged(empty);
        if (!empty) {
            return;
        }
        boolean noSites = board.jobs().stream().noneMatch(job -> job.getType() == JobType.SITE);
        emptyHolder.getChildren().setAll(noSites
                ? EmptyState.of(AppIcon.SITES, "sites.emptyState", "home.action.newSite", this::onNewSite)
                : EmptyState.of(AppIcon.SEARCH, "sites.empty"));
    }

    /**
     * One site as a card. The tick box is for selecting several to delete, so
     * a tap on it must not also open the site; everywhere else on the card
     * does open it.
     */
    private Node buildCard(Job job) {
        JobSummary summary = board.summaries().get(job.getId());
        Label title = new Label(job.getCustomer().getName() + " – " + job.getName());
        title.getStyleClass().add("site-title");
        title.setWrapText(true);
        Label status = new Label(EnumLabels.label(job.getStatus()));
        status.getStyleClass().addAll("status-pill",
                job.getStatus() == JobStatus.ACTIVE ? "status-active" : "status-completed");

        HBox heading = new HBox(CARD_SPACING, title, status);
        heading.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        VBox text = new VBox(6, heading);
        figureLine(summary).ifPresent(text.getChildren()::add);
        VBox.setVgrow(text, Priority.ALWAYS);

        Node chevron = Icons.of(AppIcon.NEXT, IconSize.BUTTON);
        HBox card = new HBox(CARD_SPACING, selection.checkBoxFor(job), text, spacer(), chevron);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("site-card");
        HBox.setHgrow(text, Priority.ALWAYS);
        card.setOnMouseClicked(event -> openSite(job, event));
        card.setCursor(javafx.scene.Cursor.HAND);
        return card;
    }

    /** "Açılış 1.000.000 ₺ · Kâr 939.900 ₺ · Kalan 175.292 ₺", as far as the user may see it. */
    private java.util.Optional<Node> figureLine(JobSummary summary) {
        if (summary == null || !summary.hasFinancials()) {
            return java.util.Optional.empty();
        }
        List<Node> parts = new ArrayList<>();
        if (summary.hasInitialBalance()) {
            parts.add(figure("home.stat.agreedFigure", Bicimlendirici.money(summary.initialBalance()), null));
            parts.add(figure("home.stat.profit.plain", Bicimlendirici.money(summary.agreedFigureProfit()),
                    summary.isInitialBalanceOverrun() ? "card-figure-due" : "card-figure-ok"));
        } else {
            parts.add(figure("home.stat.total", Bicimlendirici.money(summary.saleIncludingVat()), null));
        }
        parts.add(figure(summary.isFullyPaid() ? "home.stat.collected" : "home.stat.remaining",
                Bicimlendirici.money(summary.isFullyPaid() ? summary.collectedTotal() : summary.remaining()),
                summary.isFullyPaid() ? "card-figure-ok" : "card-figure-due"));
        FlowPane line = new FlowPane(FIGURE_SPACING, 4, parts.toArray(Node[]::new));
        line.getStyleClass().add("card-figures");
        return java.util.Optional.of(line);
    }

    private static Node figure(String labelKey, String value, String valueStyle) {
        Label label = new Label(DialogUtil.message(labelKey));
        label.getStyleClass().add("card-figure-label");
        Label amount = new Label(value);
        amount.getStyleClass().add("card-figure-value");
        if (valueStyle != null) {
            amount.getStyleClass().add(valueStyle);
        }
        HBox box = new HBox(6, label, amount);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static Region spacer() {
        Region region = new Region();
        HBox.setHgrow(region, Priority.ALWAYS);
        return region;
    }

    /** A click on the tick box selects; anywhere else opens the site. */
    private void openSite(Job job, MouseEvent event) {
        if (event.getTarget() instanceof Node target && isWithinCheckBox(target)) {
            return;
        }
        jobNavigator.openSite(job.getId());
    }

    private static boolean isWithinCheckBox(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current instanceof CheckBox) {
                return true;
            }
        }
        return false;
    }

    /** "Seçilenleri Sil": the ticked sites with their material lines, attendance and payments. */
    private void deleteSelected(List<Job> sites) {
        BulkDeleteFlow.of(sites, Job::getId, JobLabels::full)
                .itemCount("bulk.count.sites")
                .impact(jobService::bulkDeletionImpact)
                .delete(jobService::deleteAll)
                .afterwards(this::refreshAll)
                .run();
    }

    @FXML
    private void onNewSite() {
        JobFormController controller = modalStageOpener.openAndWait(ViewPaths.JOB_FORM, "job.dialog.new",
                rootContent.getScene().getWindow());
        if (controller.isSaved()) {
            refreshAll();
        }
    }
}
