package com.electrician.tracker.dto.job;

import java.math.BigDecimal;
import java.util.List;

import com.electrician.tracker.domain.job.Job;

/**
 * Main-screen summary cards, the "completed but not fully collected" site
 * list and the latest activities. {@code monthlyProfitEstimated} is set when
 * a material line of the month has no purchase price, so its cost is missing
 * from the profit. {@code monthlyMaterialCost} and {@code monthlyWageTotal}
 * are the two halves of the month's cost, kept so the screen can show how the
 * profit was arrived at rather than only its result. Money figures are
 * {@code null} for a user who may not see them ({@link #withoutFinancials()}).
 */
public record DashboardFigures(
        long activeSiteCount,
        BigDecimal monthlyRevenue,
        BigDecimal monthlyProfit,
        boolean monthlyProfitEstimated,
        BigDecimal monthlyMaterialCost,
        BigDecimal monthlyWageTotal,
        BigDecimal pendingSiteReceivable,
        BigDecimal pendingServicePayment,
        List<Job> completedSitesWithBalance,
        List<RecentActivity> recentActivities) {

    /**
     * Profit, receivables and the unpaid-site list removed; revenue stays. The
     * activities must already have been collected without payments.
     */
    public DashboardFigures withoutFinancials() {
        return new DashboardFigures(activeSiteCount, monthlyRevenue, null, false, null, null, null, null,
                List.of(), recentActivities);
    }
}
