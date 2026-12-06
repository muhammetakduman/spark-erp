package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One advance as a screen needs to read it: who was handed how much, when,
 * and why.
 *
 * <p>The entity carries the employee lazily, and these lists are built once
 * and then only read; walking a lazy association from the UI thread is how a
 * screen ends up issuing a query per row, so the name is resolved here while
 * the session is still open.
 */
public record EmployeeAdvanceLine(
        Long id,
        LocalDate date,
        Long employeeId,
        String employeeName,
        BigDecimal amount,
        String note) {
}
