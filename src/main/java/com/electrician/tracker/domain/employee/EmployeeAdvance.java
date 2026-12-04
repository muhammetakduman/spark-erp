package com.electrician.tracker.domain.employee;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.electrician.tracker.domain.job.Job;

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
 * Money handed to a worker before payday, recorded against the site he was on.
 *
 * <p>It is not a cost in its own right. What the labour costs is what the
 * attendance sheet says was earned; an advance is part of that sum paid early,
 * so counting it as well would charge the site twice for the same day. What it
 * does answer is what is still owed to the man, which the attendance sheet
 * alone cannot say.
 */
@Entity
@Table(name = "employee_advance")
public class EmployeeAdvance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private Job job;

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

    public EmployeeAdvance(Job job, Employee employee, LocalDate advanceDate, BigDecimal amount, String note) {
        this.job = job;
        this.employee = employee;
        this.advanceDate = advanceDate;
        this.amount = amount;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Job getJob() {
        return job;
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
