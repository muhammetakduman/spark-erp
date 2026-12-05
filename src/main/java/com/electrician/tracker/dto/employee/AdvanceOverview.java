package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

/**
 * Who has been handed what in a date range, across every job: a line per
 * employee with what he earned, what he has taken and what is still owed, and
 * under it every single advance.
 *
 * <p>This is the answer to "kime ne kadar avans verdim". The per-site tab
 * answers it one site at a time, which is the wrong shape when the question is
 * about a man rather than a site — he may have taken money on four of them.
 *
 * <p>Advances are money, so a user who may not see money gets {@link #empty()}
 * and the screen hides the tab rather than showing an empty one.
 */
public record AdvanceOverview(
        List<EmployeeWageSummary> employees,
        List<EmployeeAdvanceLine> advances,
        BigDecimal totalWage,
        BigDecimal totalAdvance) {

    public static AdvanceOverview empty() {
        return new AdvanceOverview(List.of(), List.of(), null, null);
    }

    /** What is still owed to everyone together; null when wages are hidden. */
    public BigDecimal totalRemaining() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(totalAdvance == null ? BigDecimal.ZERO : totalAdvance);
    }

    /** True while at least one man has been handed more than he has earned. */
    public boolean hasOverdrawnEmployee() {
        return employees.stream().anyMatch(EmployeeWageSummary::isAdvancedPastEarnings);
    }
}
