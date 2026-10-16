package com.electrician.tracker.service.report;

import java.math.BigDecimal;
import java.text.Collator;
import java.time.Month;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.material.MaterialItem;
import com.electrician.tracker.domain.product.Product;
import com.electrician.tracker.dto.job.JobBoard;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.dto.material.MaterialSummaryLine;
import com.electrician.tracker.dto.report.MonthlyReport;
import com.electrician.tracker.dto.report.MonthlyReportRow;
import com.electrician.tracker.dto.report.ReportJobFilter;
import com.electrician.tracker.dto.report.ReportTotals;
import com.electrician.tracker.dto.report.YearlyReport;
import com.electrician.tracker.service.common.KdvHesaplayici;
import com.electrician.tracker.service.employee.AttendanceMath;
import com.electrician.tracker.service.job.JobSummaryCalculator;

/**
 * Pure monthly/yearly report figures from an already-loaded {@link JobBoard}.
 * <p>
 * A month holds what happened in it: material lines and wages dated in the
 * month, and a job's service and labor fees when the job started in it. The
 * same rule drives the main screen ({@link JobSummaryCalculator#calculateForMonth}),
 * so the two never disagree — a site opened in September whose materials
 * arrived in October shows that spending under October on both.
 * <p>
 * A job therefore appears in every month it saw activity, not only the month
 * it opened. What is collected and still owed are running balances of the
 * whole job rather than monthly flows, because a receivable belongs to no
 * single month.
 */
public class AylikRaporHesaplayici {

    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private final JobSummaryCalculator summaryCalculator = new JobSummaryCalculator();

    public MonthlyReport monthly(JobBoard board, YearMonth month, ReportJobFilter filter) {
        List<Job> jobs = board.jobs().stream()
                .filter(job -> filter.matches(job.getType()))
                .filter(job -> JobSummaryCalculator.hasActivityIn(job, board.materialsFor(job.getId()),
                        board.attendancesFor(job.getId()), month))
                .sorted(Comparator.comparing(Job::getStartDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Job::getId))
                .toList();
        List<MonthlyReportRow> rows = jobs.stream().map(job -> row(board, job, month)).toList();
        ReportTotals totals = rows.stream().map(MonthlyReportRow::figures).reduce(ReportTotals.ZERO, ReportTotals::plus);
        List<MaterialItem> materials = jobs.stream()
                .flatMap(job -> board.materialsFor(job.getId()).stream())
                .filter(item -> JobSummaryCalculator.isInMonth(item.getItemDate(), month))
                .toList();
        List<Attendance> attendances = jobs.stream()
                .flatMap(job -> board.attendancesFor(job.getId()).stream())
                .filter(a -> JobSummaryCalculator.isInMonth(a.getAttendanceDate(), month))
                .toList();
        return new MonthlyReport(month, filter, rows, totals, summarizeMaterials(materials),
                AttendanceMath.summarizeByEmployee(attendances));
    }

    public YearlyReport yearly(JobBoard board, int year, ReportJobFilter filter) {
        Map<YearMonth, ReportTotals> byMonth = new LinkedHashMap<>();
        for (Month month : Month.values()) {
            byMonth.put(YearMonth.of(year, month), ReportTotals.ZERO);
        }
        for (YearMonth month : byMonth.keySet().stream().toList()) {
            for (Job job : board.jobs()) {
                if (!filter.matches(job.getType())) {
                    continue;
                }
                if (JobSummaryCalculator.hasActivityIn(job, board.materialsFor(job.getId()),
                        board.attendancesFor(job.getId()), month)) {
                    byMonth.merge(month, ReportTotals.of(summaryCalculator.calculateForMonth(job,
                            board.materialsFor(job.getId()), board.attendancesFor(job.getId()),
                            board.paymentsFor(job.getId()), month)), ReportTotals::plus);
                }
            }
        }
        List<YearlyReport.MonthTotals> months = byMonth.entrySet().stream()
                .map(entry -> new YearlyReport.MonthTotals(entry.getKey(), entry.getValue()))
                .toList();
        ReportTotals total = byMonth.values().stream().reduce(ReportTotals.ZERO, ReportTotals::plus);
        return new YearlyReport(year, filter, months, total);
    }

    private MonthlyReportRow row(JobBoard board, Job job, YearMonth month) {
        JobSummary monthly = summaryCalculator.calculateForMonth(job, board.materialsFor(job.getId()),
                board.attendancesFor(job.getId()), board.paymentsFor(job.getId()), month);
        return new MonthlyReportRow(job.getId(), job.getStartDate(), job.getCustomer().getName(), job.getName(),
                job.getType(), ReportTotals.of(monthly));
    }

    /** Per product, most used first; purchase and sale VAT-exclusive, as in the job summaries. */
    static List<MaterialSummaryLine> summarizeMaterials(List<MaterialItem> materials) {
        Map<Long, List<MaterialItem>> byProduct = new LinkedHashMap<>();
        for (MaterialItem item : materials) {
            byProduct.computeIfAbsent(item.getProduct().getId(), id -> new java.util.ArrayList<>()).add(item);
        }
        Comparator<MaterialSummaryLine> byName = Comparator.comparing(MaterialSummaryLine::productName,
                Collator.getInstance(TURKISH));
        return byProduct.entrySet().stream()
                .map(entry -> summaryLine(entry.getValue().get(0).getProduct(), entry.getValue()))
                .sorted(Comparator.comparing(MaterialSummaryLine::quantity).reversed().thenComparing(byName))
                .toList();
    }

    private static MaterialSummaryLine summaryLine(Product product, List<MaterialItem> items) {
        BigDecimal quantity = items.stream().map(MaterialItem::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal purchase = KdvHesaplayici.calculate(JobSummaryCalculator.purchaseLines(items)).excludingVat();
        BigDecimal sale = KdvHesaplayici.calculate(JobSummaryCalculator.materialSaleLines(items)).excludingVat();
        return new MaterialSummaryLine(product.getName(), product.getUnit(), quantity, purchase, sale);
    }
}
