package com.electrician.tracker.ui.util.navigation;

import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.ui.controller.job.ServiceListController;
import com.electrician.tracker.ui.controller.job.SiteDetailController;
import org.springframework.stereotype.Component;

/**
 * Opens a job from anywhere (usage history, monthly report, dashboard, a
 * quote): a site on a screen of its own, a service on the "Servisler" page
 * with its row selected. A site can also be opened straight on its materials
 * with one material group chosen.
 */
@Component
public class JobNavigator {

    private final ContentNavigator contentNavigator;

    public JobNavigator(ContentNavigator contentNavigator) {
        this.contentNavigator = contentNavigator;
    }

    public void open(Long jobId, JobType type) {
        if (type == JobType.SITE) {
            openSite(jobId);
        } else {
            contentNavigator.<ServiceListController>show(ViewPaths.SERVICES, page -> page.focusJob(jobId));
        }
    }

    /** One site, filling the window. */
    public void openSite(Long jobId) {
        contentNavigator.<SiteDetailController>show(ViewPaths.SITE_DETAIL, page -> page.showJob(jobId));
    }

    /** A site with its "Malzemeler" tab open on {@code groupName} ({@code null} = "Kategorisiz"). */
    public void openSiteGroup(Long jobId, String groupName) {
        contentNavigator.<SiteDetailController>show(ViewPaths.SITE_DETAIL,
                page -> page.showJobGroup(jobId, groupName));
    }

    public void showSites() {
        contentNavigator.show(ViewPaths.SITES);
    }

    public void showServices() {
        contentNavigator.show(ViewPaths.SERVICES);
    }
}
