package com.electrician.tracker.dto.employee;

import java.math.BigDecimal;

import com.electrician.tracker.domain.employee.Employee;

/**
 * One man's standing account: everything he has worked, everything he has
 * been handed, and the difference — which is what gets paid.
 *
 * <p>These are lifetime figures, not a month's. The personnel screen is where
 * someone asks "what do I owe this man", and that question has no date range
 * in it; the Personel Puantajı screen is the one for a particular month.
 *
 * <p>Money is money, so a user who may not see wages gets the day count and
 * nothing else: the three amounts come back null rather than zero, because
 * zero is a claim and null is an absence.
 */
public record EmployeeAccount(
        Employee employee,
        BigDecimal dayCount,
        BigDecimal totalWage,
        BigDecimal advanceTotal,
        BigDecimal wagePaidTotal) {

    /** What is still to be handed over: earned less already taken. */
    public BigDecimal remainingPayment() {
        if (totalWage == null) {
            return null;
        }
        return totalWage.subtract(zeroIfNull(advanceTotal)).subtract(zeroIfNull(wagePaidTotal));
    }

    /** Everything handed over, advance or wages. */
    public BigDecimal paidTotal() {
        if (totalWage == null) {
            return null;
        }
        return zeroIfNull(advanceTotal).add(zeroIfNull(wagePaidTotal));
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /**
     * Where he stands. {@code NOTHING_YET} is not "paid up": it is a man with
     * no days and no money, and saying "Ödendi" about him would be a lie.
     */
    public Settlement settlement() {
        BigDecimal remaining = remainingPayment();
        if (remaining == null) {
            return null;
        }
        if (!hasHistory()) {
            return Settlement.NOTHING_YET;
        }
        int sign = remaining.signum();
        if (sign > 0) {
            return Settlement.OWED;
        }
        return sign == 0 ? Settlement.SETTLED : Settlement.OVERDRAWN;
    }

    private boolean hasHistory() {
        return (dayCount != null && dayCount.signum() != 0)
                || (advanceTotal != null && advanceTotal.signum() != 0)
                || (wagePaidTotal != null && wagePaidTotal.signum() != 0);
    }

    public enum Settlement {
        /** Nothing worked and nothing taken. */
        NOTHING_YET,
        /** Still owed money. */
        OWED,
        /** Earned and taken match exactly. */
        SETTLED,
        /** Handed more than he has worked for. */
        OVERDRAWN
    }
}
