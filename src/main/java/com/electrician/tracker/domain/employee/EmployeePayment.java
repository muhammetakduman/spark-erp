package com.electrician.tracker.domain.employee;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Money handed to a worker: an advance paid early, or the wages themselves.
 *
 * <p>It belongs to the man, not to a site. He is paid for his week, and that
 * week may have been spread over three jobs; nobody counting out the cash is
 * deciding which one it comes out of.
 *
 * <p>Neither kind is a cost in its own right. What the labour costs is what
 * the attendance sheet says was earned; this is that sum changing hands, so
 * counting it as well would charge for the same day twice. What it answers is
 * what is still owed to the man, which the attendance sheet alone cannot say.
 */
@Entity
@Table(name = "employee_payment")
public class EmployeePayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private PaymentKind kind;

    private String note;

    protected EmployeePayment() {
    }

    public EmployeePayment(Employee employee, LocalDate paymentDate, BigDecimal amount, PaymentKind kind,
            String note) {
        this.employee = employee;
        this.paymentDate = paymentDate;
        this.amount = amount;
        this.kind = kind;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(LocalDate paymentDate) {
        this.paymentDate = paymentDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public PaymentKind getKind() {
        return kind;
    }

    public void setKind(PaymentKind kind) {
        this.kind = kind;
    }

    public boolean isAdvance() {
        return kind == PaymentKind.ADVANCE;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
