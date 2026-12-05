package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

import com.electrician.tracker.domain.job.JobType;

/** One job's share of an employee's attendance within a date range. */
public record EmployeeJobAttendance(
        Long jobId,
        JobType jobType,
        String jobLabel,
        BigDecimal dayCount,
        BigDecimal totalWage,
        BigDecimal advanceTotal,
        List<WorkedDay> days) {

    /**
     * What is still owed for this job: earned less what has already been
     * handed over. Null while wages are hidden, and negative when the man has
     * taken more here than he has worked for.
     */
    public BigDecimal remainingPayment() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(advanceTotal == null ? BigDecimal.ZERO : advanceTotal);
    }

    public boolean isAdvancedPastEarnings() {
        BigDecimal remaining = remainingPayment();
        return remaining != null && remaining.signum() < 0;
    }

    /** True for a job where he took money but has not yet worked a day. */
    public boolean isAdvanceOnly() {
        return dayCount == null || dayCount.signum() == 0;
    }

    public EmployeeJobAttendance withoutWages() {
        return new EmployeeJobAttendance(jobId, jobType, jobLabel, dayCount, null, null, days);
    }
}
