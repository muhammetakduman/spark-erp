package com.electrician.tracker.service.job;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobStatus;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.dto.job.DashboardFigures;
import com.electrician.tracker.dto.job.JobBoard;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.dto.job.RecentActivity;

/**
 * Pure calculation of the main-screen figures from an already-loaded
 * {@link JobBoard}; no queries, so refreshing one job never reloads the rest.
 * <p>
 * The month's figures come from {@link JobSummaryCalculator#calculateForMonth},
 * the same rule the monthly report uses, so the two screens can never disagree
 * about what a month earned: material lines and wages count in the month of
 * their own date, fees in the month the job started.
 */
public class DashboardCalculator {

    static final int RECENT_ACTIVITY_LIMIT = 5;
    private static final int MONEY_SCALE = 2;

    private final RecentActivities recentActivities = new RecentActivities();
    private final JobSummaryCalculator summaryCalculator = new JobSummaryCalculator();

    public DashboardFigures calculate(JobBoard board, YearMonth month) {
        return calculate(board, month, Set.of(RecentActivity.Kind.values()));
    }

    /** {@code activityKinds}: which kinds of activity the "son hareketler" list may show. */
    public DashboardFigures calculate(JobBoard board, YearMonth month, Set<RecentActivity.Kind> activityKinds) {
        List<Job> sites = jobsOfType(board, JobType.SITE);
        long activeSiteCount = sites.stream().filter(job -> job.getStatus() == JobStatus.ACTIVE).count();
        List<Job> completedWithBalance = sites.stream()
                .filter(job -> job.getStatus() == JobStatus.COMPLETED)
                .filter(job -> hasBalance(board.summaries().get(job.getId())))
                .sorted(Comparator.comparing(Job::getStartDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        BigDecimal monthlyRevenue = BigDecimal.ZERO;
        BigDecimal monthlyProfit = BigDecimal.ZERO;
        BigDecimal monthlyMaterialCost = BigDecimal.ZERO;
        BigDecimal monthlyWageTotal = BigDecimal.ZERO;
        boolean missingPurchasePrice = false;
        for (Job job : board.jobs()) {
            JobSummary monthly = summaryCalculator.calculateForMonth(job, board.materialsFor(job.getId()),
                    board.attendancesFor(job.getId()), board.paymentsFor(job.getId()), month);
            monthlyRevenue = monthlyRevenue.add(monthly.saleExcludingVat());
            monthlyProfit = monthlyProfit.add(monthly.profit());
            monthlyMaterialCost = monthlyMaterialCost.add(monthly.materialPurchaseTotal());
            monthlyWageTotal = monthlyWageTotal.add(monthly.attendanceTotal());
            missingPurchasePrice |= monthly.isProfitEstimated();
        }

        return new DashboardFigures(activeSiteCount, scale(monthlyRevenue), scale(monthlyProfit),
                missingPurchasePrice, scale(monthlyMaterialCost), scale(monthlyWageTotal),
                pendingBalance(board, sites), pendingBalance(board, jobsOfType(board, JobType.SERVICE)),
                completedWithBalance,
                recentActivities.latest(board, activityKinds, RECENT_ACTIVITY_LIMIT));
    }

    /** What customers still owe on the services of an already-loaded board. */
    public BigDecimal pendingServicePayment(JobBoard board) {
        return pendingBalance(board, jobsOfType(board, JobType.SERVICE));
    }

    private static BigDecimal pendingBalance(JobBoard board, List<Job> jobs) {
        return scale(jobs.stream()
                .map(job -> board.summaries().get(job.getId()))
                .filter(DashboardCalculator::hasBalance)
                .map(JobSummary::remaining)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static List<Job> jobsOfType(JobBoard board, JobType type) {
        return board.jobs().stream().filter(job -> job.getType() == type).toList();
    }

    private static boolean hasBalance(JobSummary summary) {
        return summary != null && summary.remaining() != null && summary.remaining().signum() > 0;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
