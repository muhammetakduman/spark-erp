package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.util.List;

import com.electrician.tracker.domain.job.JobType;

/**
 * One job's share of an employee's attendance within a date range.
 *
 * <p>No advance figure here: an advance is handed to the man, not charged to
 * a job, so there is no honest way to say how much of it belongs to this one.
 * What is still owed him is a question about the man, and the report answers
 * it once, for the whole range.
 */
public record EmployeeJobAttendance(
        Long jobId,
        JobType jobType,
        String jobLabel,
        BigDecimal dayCount,
        BigDecimal totalWage,
        List<WorkedDay> days) {

    public EmployeeJobAttendance withoutWages() {
        return new EmployeeJobAttendance(jobId, jobType, jobLabel, dayCount, null, days);
    }
}
