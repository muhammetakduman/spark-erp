package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.electrician.tracker.domain.employee.PaymentKind;

/**
 * One payment as a screen needs to read it: who was handed how much, when,
 * whether it was an advance or his wages, and why.
 *
 * <p>The entity carries the employee lazily, and these lists are built once
 * and then only read; walking a lazy association from the UI thread is how a
 * screen ends up issuing a query per row, so the name is resolved here while
 * the session is still open.
 */
public record EmployeePaymentLine(
        Long id,
        LocalDate date,
        Long employeeId,
        String employeeName,
        BigDecimal amount,
        PaymentKind kind,
        String note) {

    public boolean isAdvance() {
        return kind == PaymentKind.ADVANCE;
    }
}
