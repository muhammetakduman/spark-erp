package com.electrician.tracker.domain.employee;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Money handed to a worker before payday.
 *
 * <p>It belongs to the man, not to a site. He is paid for his week, and that
 * week may have been spent on three different jobs; whoever counts out the
 * cash is not deciding which one it comes out of. Hanging it off a job made
 * one payment look like three when the week was split, and made a site's
 * figures claim something they could not know.
 *
 * <p>It is not a cost in its own right either. What the labour costs is what
 * the attendance sheet says was earned; an advance is part of that sum paid
 * early, so counting it as well would charge for the same day twice. What it
 * answers is what is still owed to the man, which the attendance sheet alone
 * cannot say.
 */
@Entity
@Table(name = "employee_advance")
public class EmployeeAdvance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "advance_date", nullable = false)
    private LocalDate advanceDate;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    private String note;

    protected EmployeeAdvance() {
    }

    public EmployeeAdvance(Employee employee, LocalDate advanceDate, BigDecimal amount, String note) {
        this.employee = employee;
        this.advanceDate = advanceDate;
        this.amount = amount;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public LocalDate getAdvanceDate() {
        return advanceDate;
    }

    public void setAdvanceDate(LocalDate advanceDate) {
        this.advanceDate = advanceDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
