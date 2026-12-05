package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One advance as a screen needs to read it: who was handed how much, on which
 * job, when, and why.
 *
 * <p>The entity itself carries the job and the employee, so a screen could
 * walk them — but these lists are built once and then only read, and walking
 * a lazy association from the UI thread is how a screen ends up issuing a
 * query per row. The label is resolved here instead, while the session is
 * still open.
 */
public record EmployeeAdvanceLine(
        Long id,
        LocalDate date,
        Long jobId,
        String jobLabel,
        Long employeeId,
        String employeeName,
        BigDecimal amount,
        String note) {
}
