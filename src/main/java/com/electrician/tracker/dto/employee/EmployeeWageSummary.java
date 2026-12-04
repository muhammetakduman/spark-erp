package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

/**
 * Per-employee attendance total within a job. {@code dayCount} is the sum of
 * day factors (e.g. 2.5), never a row count; {@code averageWage} is the
 * average full-day wage (total / dayCount).
 *
 * <p>{@code advanceTotal} is what the man has already been handed against
 * those days. It is not a cost of its own — the cost is what was earned — so
 * it never enters the job's profit; it only says how much of the wage has
 * been paid and how much is still owed.
 */
public record EmployeeWageSummary(
        Long employeeId,
        String employeeName,
        boolean master,
        BigDecimal dayCount,
        BigDecimal averageWage,
        BigDecimal totalWage,
        BigDecimal advanceTotal,
        List<WorkedDay> days) {

    /** Day counts only; every money figure is removed. */
    public EmployeeWageSummary withoutWages() {
        return new EmployeeWageSummary(employeeId, employeeName, master, dayCount, null, null, null, days);
    }

    /**
     * What is still owed to this man for this site: what he earned less what
     * he has been handed. Negative when he was advanced more than he has
     * worked for so far, which is normal mid-job and worth seeing.
     */
    public BigDecimal remainingPayment() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(advanceTotal == null ? BigDecimal.ZERO : advanceTotal);
    }

    /** True when more has been handed over than has been earned so far. */
    public boolean isAdvancedPastEarnings() {
        BigDecimal remaining = remainingPayment();
        return remaining != null && remaining.signum() < 0;
    }
}
