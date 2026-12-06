package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

/**
 * An employee's attendance in a date range, grouped by job, with overall
 * totals and every advance he was handed in the same range.
 *
 * <p>The three figures that matter together are the earnings, the advances and
 * the difference, because the difference is what actually gets paid out at the
 * end of the month. An advance is not a cost of its own — it is part of the
 * wage, handed over early — so it never increases what a job cost.
 */
public record EmployeeAttendanceReport(
        List<EmployeeJobAttendance> jobs,
        BigDecimal dayCount,
        BigDecimal totalWage,
        BigDecimal advanceTotal,
        BigDecimal wagePaidTotal,
        List<EmployeePaymentLine> payments) {

    /** Earned less taken: what is still to be paid for this range. */
    public BigDecimal remainingPayment() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(zeroIfNull(advanceTotal)).subtract(zeroIfNull(wagePaidTotal));
    }

    /** Everything handed over in the range, of either kind. */
    public BigDecimal paidTotal() {
        if (totalWage == null) {
            return null;
        }
        return zeroIfNull(advanceTotal).add(zeroIfNull(wagePaidTotal));
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /** He has been handed more than he has earned in this range. */
    public boolean isAdvancedPastEarnings() {
        BigDecimal remaining = remainingPayment();
        return remaining != null && remaining.signum() < 0;
    }

    public boolean hasPayments() {
        return !payments.isEmpty();
    }

    /** Day counts only; every wage and advance total is removed. */
    public EmployeeAttendanceReport withoutWages() {
        return new EmployeeAttendanceReport(jobs.stream().map(EmployeeJobAttendance::withoutWages).toList(),
                dayCount, null, null, null, List.of());
    }
}
