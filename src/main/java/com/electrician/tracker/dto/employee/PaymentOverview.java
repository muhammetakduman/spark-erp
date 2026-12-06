package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

/**
 * Who has been handed what in a date range, across every job: a line per
 * employee with what he earned, what he has taken and what is still owed, and
 * under it every single payment.
 *
 * <p>This is the answer to "kime ne kadar verdim". The per-site tab answers it
 * one site at a time, which is the wrong shape when the question is about a
 * man rather than a site — he may have been paid for a week spent on four.
 *
 * <p>Money, so a user who may not see it gets {@link #empty()} and the screen
 * hides the tab rather than showing an empty one.
 */
public record PaymentOverview(
        List<EmployeeWageSummary> employees,
        List<EmployeePaymentLine> payments,
        BigDecimal totalWage,
        BigDecimal totalAdvance,
        BigDecimal totalWagePaid) {

    public static PaymentOverview empty() {
        return new PaymentOverview(List.of(), List.of(), null, null, null);
    }

    /** Everything handed over, of either kind. */
    public BigDecimal totalPaid() {
        if (totalWage == null) {
            return null;
        }
        return zeroIfNull(totalAdvance).add(zeroIfNull(totalWagePaid));
    }

    /** What is still owed to everyone together; null when wages are hidden. */
    public BigDecimal totalRemaining() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(zeroIfNull(totalAdvance)).subtract(zeroIfNull(totalWagePaid));
    }

    /** True while at least one man has been handed more than he has earned. */
    public boolean hasOverdrawnEmployee() {
        return employees.stream().anyMatch(EmployeeWageSummary::isAdvancedPastEarnings);
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
