package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

/**
 * Per-employee attendance total. {@code dayCount} is the sum of day factors
 * (e.g. 2.5), never a row count; {@code averageWage} is the average full-day
 * wage (total / dayCount).
 *
 * <p>{@code advanceTotal} and {@code wagePaidTotal} are what the man has
 * already been handed, kept apart because they answer different questions:
 * one is money paid early, the other is the settlement. Both come off what he
 * is owed by the same amount, and neither is a cost of its own — the cost is
 * what was earned.
 */
public record EmployeeWageSummary(
        Long employeeId,
        String employeeName,
        boolean master,
        BigDecimal dayCount,
        BigDecimal averageWage,
        BigDecimal totalWage,
        BigDecimal advanceTotal,
        BigDecimal wagePaidTotal,
        List<WorkedDay> days) {

    /** Day counts only; every money figure is removed. */
    public EmployeeWageSummary withoutWages() {
        return new EmployeeWageSummary(employeeId, employeeName, master, dayCount, null, null, null, null, days);
    }

    /** Everything handed over, whatever it was called. */
    public BigDecimal paidTotal() {
        if (advanceTotal == null && wagePaidTotal == null) {
            return null;
        }
        return zeroIfNull(advanceTotal).add(zeroIfNull(wagePaidTotal));
    }

    /**
     * What is still owed to this man: what he earned less what he has been
     * handed. Negative when he was paid more than he has worked for, which is
     * normal mid-job and worth seeing.
     */
    public BigDecimal remainingPayment() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(zeroIfNull(advanceTotal)).subtract(zeroIfNull(wagePaidTotal));
    }

    /** True when more has been handed over than has been earned so far. */
    public boolean isAdvancedPastEarnings() {
        BigDecimal remaining = remainingPayment();
        return remaining != null && remaining.signum() < 0;
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
