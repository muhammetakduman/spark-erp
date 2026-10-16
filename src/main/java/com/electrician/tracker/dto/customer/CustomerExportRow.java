package com.electrician.tracker.dto.customer;

import java.math.BigDecimal;

/**
 * One customer as it goes into the export: the fields the list shows, plus
 * what is still owed. {@code outstanding} is {@code null} when the customer
 * owes nothing or the user may not see receivables at all.
 */
public record CustomerExportRow(
        String name,
        boolean active,
        String phone,
        String address,
        String email,
        String taxNo,
        BigDecimal outstanding) {
}
