package com.electrician.tracker.domain.employee;

/**
 * Why money was handed to a worker.
 *
 * <p>Both kinds reduce what he is owed by the same amount — the difference is
 * not arithmetic, it is what you can ask afterwards. "How much have I advanced
 * Serkan this month" is a real question, and it stops having an answer the
 * moment his wages are recorded as an advance too.
 */
public enum PaymentKind {
    /** Paid early, against days not yet settled. */
    ADVANCE,
    /** The settlement itself: wages for work done. */
    WAGE
}
