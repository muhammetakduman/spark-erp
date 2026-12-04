package com.electrician.tracker.service.job;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.domain.job.Payment;
import com.electrician.tracker.domain.material.MaterialItem;
import com.electrician.tracker.dto.common.VatBreakdown;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.service.common.KdvHesaplayici;
import com.electrician.tracker.service.employee.AttendanceMath;
import com.electrician.tracker.service.material.MaterialPriceCalculator;

/**
 * Pure calculation of {@link JobSummary} figures from already-loaded entity
 * lists. A job's cost is what it consumed — the VAT-exclusive purchase price
 * of its materials plus the wages of everyone who worked on it — and its
 * profit is the VAT-exclusive sale less that cost. Kept free of Spring/repository dependencies so it can be unit
 * tested directly against plain constructed entities. All VAT maths is
 * delegated to {@link KdvHesaplayici}.
 */
public class JobSummaryCalculator {

    private static final int MONEY_SCALE = 2;

    public JobSummary calculate(Job job, List<MaterialItem> materialItems, List<Attendance> attendances,
            List<Payment> payments) {
        return calculate(job, materialItems, attendances, payments, List.of());
    }

    /**
     * {@code advances} change no total: what the labour costs is what the
     * attendance sheet says was earned, and an advance is part of that sum
     * paid early. They are carried into the per-employee rows so the screen
     * can say how much of each man's wage is still owed.
     */
    public JobSummary calculate(Job job, List<MaterialItem> materialItems, List<Attendance> attendances,
            List<Payment> payments, List<EmployeeAdvance> advances) {
        VatBreakdown materialSale = KdvHesaplayici.calculate(materialSaleLines(materialItems));
        VatBreakdown sale = saleBreakdown(job, materialItems);
        BigDecimal materialPurchaseTotal = KdvHesaplayici.calculate(purchaseLines(materialItems)).excludingVat();
        int materialPurchaseMissingCount = countMissingPurchasePrice(materialItems);
        BigDecimal attendanceDayCount = AttendanceMath.dayCount(attendances);
        BigDecimal attendanceTotal = AttendanceMath.totalWage(attendances);
        List<EmployeeWageSummary> employeeWageSummaries =
                AttendanceMath.summarizeByEmployee(attendances, advances);

        // Wages are a real cost of the job: a site that paid three people for a
        // week has spent that money as surely as it spent the money on cable.
        // Leaving them out made every labour-heavy job look more profitable
        // than it was.
        BigDecimal cost = materialPurchaseTotal.add(attendanceTotal);
        BigDecimal profit = sale.excludingVat().subtract(cost);

        boolean isSite = job.getType() == JobType.SITE;
        BigDecimal collectedTotal = sumPayments(payments);
        // A service marked "payment received" is settled in full, whatever was entered as payments.
        boolean settled = !isSite && job.isPaymentReceived();
        BigDecimal remaining = settled ? BigDecimal.ZERO : sale.includingVat().subtract(collectedTotal);
        Boolean paymentReceived = isSite ? null : job.isPaymentReceived();

        // What a site was taken on for, less what has actually been spent out of
        // it: the money still in hand. The figure the customer has been charged
        // answers a different question (how much of the job is done) and is
        // carried separately as the sale, so the card can show both.
        BigDecimal initialBalance = isSite ? job.getInitialBalance() : null;
        BigDecimal initialBalanceRemaining = initialBalance == null ? null
                : scale(initialBalance.subtract(cost));

        return new JobSummary(
                job.getId(),
                job.getType(),
                materialSale.excludingVat(),
                materialSale.includingVat(),
                scale(materialPurchaseTotal),
                materialPurchaseMissingCount,
                attendanceDayCount,
                attendanceTotal,
                employeeWageSummaries,
                sale,
                sale.excludingVat(),
                sale.vatTotal(),
                sale.includingVat(),
                scale(cost),
                scale(profit),
                scale(collectedTotal),
                scale(remaining),
                scale(initialBalance),
                initialBalanceRemaining,
                paymentReceived,
                countForeignCurrencyLines(materialItems));
    }

    /**
     * The job's figures counting only what falls inside {@code month}: the
     * material lines and the attendance dated in it, and the service and
     * labor fees when the job itself started in it (a fee belongs to the month
     * the job was taken on, there being no other date to hang it on).
     *
     * <p>This is the one rule by which a month is attributed, used by both the
     * main screen and the monthly report, so the two can never disagree about
     * what a month earned. Attributing by the line's own date is what makes a
     * September job whose materials arrived in October count as October
     * spending, which is how the month is actually closed.
     *
     * <p>What is collected and what is still owed are running balances rather
     * than monthly flows, so they are taken from the job as a whole: a
     * receivable does not belong to a month.
     */
    public JobSummary calculateForMonth(Job job, List<MaterialItem> materialItems, List<Attendance> attendances,
            List<Payment> payments, YearMonth month) {
        List<MaterialItem> monthMaterials = inMonth(materialItems, MaterialItem::getItemDate, month);
        List<Attendance> monthAttendances = inMonth(attendances, Attendance::getAttendanceDate, month);
        boolean feesCount = isInMonth(job.getStartDate(), month);

        VatBreakdown materialSale = KdvHesaplayici.calculate(materialSaleLines(monthMaterials));
        List<KdvHesaplayici.Line> saleLines = new ArrayList<>(materialSaleLines(monthMaterials));
        if (feesCount) {
            saleLines.addAll(feeLines(job));
        }
        VatBreakdown sale = KdvHesaplayici.calculate(saleLines);

        BigDecimal materialPurchaseTotal = KdvHesaplayici.calculate(purchaseLines(monthMaterials)).excludingVat();
        BigDecimal attendanceTotal = AttendanceMath.totalWage(monthAttendances);
        BigDecimal cost = materialPurchaseTotal.add(attendanceTotal);

        boolean isSite = job.getType() == JobType.SITE;
        BigDecimal collectedTotal = sumPayments(payments);
        boolean settled = !isSite && job.isPaymentReceived();
        BigDecimal remaining = settled ? BigDecimal.ZERO
                : saleBreakdown(job, materialItems).includingVat().subtract(collectedTotal);

        return new JobSummary(
                job.getId(),
                job.getType(),
                materialSale.excludingVat(),
                materialSale.includingVat(),
                scale(materialPurchaseTotal),
                countMissingPurchasePrice(monthMaterials),
                AttendanceMath.dayCount(monthAttendances),
                attendanceTotal,
                AttendanceMath.summarizeByEmployee(monthAttendances),
                sale,
                sale.excludingVat(),
                sale.vatTotal(),
                sale.includingVat(),
                scale(cost),
                scale(sale.excludingVat().subtract(cost)),
                scale(collectedTotal),
                scale(remaining),
                null,
                null,
                isSite ? null : job.isPaymentReceived(),
                countForeignCurrencyLines(monthMaterials));
    }

    /** Whether anything at all of this job falls in the month. */
    public static boolean hasActivityIn(Job job, List<MaterialItem> materialItems, List<Attendance> attendances,
            YearMonth month) {
        return isInMonth(job.getStartDate(), month)
                || !inMonth(materialItems, MaterialItem::getItemDate, month).isEmpty()
                || !inMonth(attendances, Attendance::getAttendanceDate, month).isEmpty();
    }

    private static <T> List<T> inMonth(List<T> rows, Function<T, LocalDate> date, YearMonth month) {
        return rows.stream().filter(row -> isInMonth(date.apply(row), month)).toList();
    }

    public static boolean isInMonth(LocalDate date, YearMonth month) {
        return date != null && YearMonth.from(date).equals(month);
    }

    /** Everything the customer is charged: material lines plus service and labor fees. */
    public VatBreakdown saleBreakdown(Job job, List<MaterialItem> materialItems) {
        List<KdvHesaplayici.Line> lines = new ArrayList<>(materialSaleLines(materialItems));
        lines.addAll(feeLines(job));
        return KdvHesaplayici.calculate(lines);
    }

    /** The job's service and labor fees as priced lines. */
    static List<KdvHesaplayici.Line> feeLines(Job job) {
        return List.of(
                new KdvHesaplayici.Line(job.getServiceFee(), job.getServiceFeeVatRate(),
                        job.getServiceFeeVatIncluded()),
                new KdvHesaplayici.Line(job.getLaborFee(), job.getLaborFeeVatRate(), job.getLaborFeeVatIncluded()));
    }

    public static List<KdvHesaplayici.Line> materialSaleLines(List<MaterialItem> items) {
        return items.stream()
                .map(item -> new KdvHesaplayici.Line(MaterialPriceCalculator.saleTotal(item),
                        item.getVatRate(), item.getVatIncluded()))
                .toList();
    }

    /** Purchase cost lines (lira value frozen at purchase) with their own purchase VAT; lines without a purchase price are skipped. */
    public static List<KdvHesaplayici.Line> purchaseLines(List<MaterialItem> items) {
        return items.stream()
                .filter(item -> item.getPurchaseUnitPriceTl() != null)
                .map(item -> new KdvHesaplayici.Line(item.getQuantity().multiply(item.getPurchaseUnitPriceTl()),
                        item.getPurchaseVatRate(), item.getPurchaseVatIncluded()))
                .toList();
    }

    static int countForeignCurrencyLines(List<MaterialItem> items) {
        return (int) items.stream().filter(MaterialItem::isForeignCurrencyPurchase).count();
    }

    public static int countMissingPurchasePrice(List<MaterialItem> items) {
        return (int) items.stream().filter(item -> item.getPurchaseUnitPriceTl() == null).count();
    }

    private BigDecimal sumPayments(List<Payment> payments) {
        return payments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
