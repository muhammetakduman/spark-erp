package com.electrician.tracker.dto.customer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The customer list as it stood on screen, ready to be written to a file.
 * The rows are exactly the ones shown, so the debtors filter carries into the
 * output. {@code withReceivables} is false for a user who may not see money,
 * and then no balance column is written at all and {@code outstandingTotal}
 * is zero.
 */
public record CustomerListExport(
        List<CustomerExportRow> rows,
        boolean withReceivables,
        boolean debtorsOnly,
        BigDecimal outstandingTotal,
        LocalDate exportedOn) {
}
