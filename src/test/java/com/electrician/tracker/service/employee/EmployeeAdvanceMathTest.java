package com.electrician.tracker.service.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.customer.Customer;
import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobStatus;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.service.job.JobSummaryCalculator;
import org.junit.jupiter.api.Test;

/**
 * What an advance does and — more importantly — what it must not do: it is
 * money paid against wages already earned, so it never becomes a second cost
 * of the site.
 */
class EmployeeAdvanceMathTest {

    private final JobSummaryCalculator calculator = new JobSummaryCalculator();
    private final Customer customer = new Customer("Ahmet Yılmaz", null, null, null, null);
    private final Employee master = new Employee("Mehmet Usta", BigDecimal.valueOf(2000), true, true);
    private final Employee helper = new Employee("Ali Çırak", BigDecimal.valueOf(1000), false, true);

    private Job site() {
        Job job = new Job(customer, JobType.SITE, "Villa", null, LocalDate.of(2026, 9, 1), null,
                JobStatus.ACTIVE, null, null, false, null);
        job.setInitialBalance(new BigDecimal("500000"));
        return job;
    }

    @Test
    void anAdvanceIsSubtractedFromWhatTheManIsOwedNotAddedToTheCost() {
        Job job = site();
        // Three full days at 2.000 = 6.000 earned.
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)),
                new Attendance(job, master, LocalDate.of(2026, 9, 3), BigDecimal.valueOf(2000)),
                new Attendance(job, master, LocalDate.of(2026, 9, 4), BigDecimal.valueOf(2000)));
        List<EmployeeAdvance> advances = List.of(
                new EmployeeAdvance(job, master, LocalDate.of(2026, 9, 3), BigDecimal.valueOf(2500), null));

        JobSummary summary = calculator.calculate(job, List.of(), attendances, List.of(), advances);

        // The site still costs what was earned; the advance is part of it, paid early.
        assertThat(summary.attendanceTotal()).isEqualByComparingTo("6000.00");
        assertThat(summary.costExcludingVat()).isEqualByComparingTo("6000.00");
        assertThat(summary.agreedFigureProfit()).isEqualByComparingTo("494000.00");

        EmployeeWageSummary row = summary.employeeWageSummaries().get(0);
        assertThat(row.totalWage()).isEqualByComparingTo("6000.00");
        assertThat(row.advanceTotal()).isEqualByComparingTo("2500.00");
        assertThat(row.remainingPayment()).isEqualByComparingTo("3500.00");
        assertThat(row.isAdvancedPastEarnings()).isFalse();
    }

    @Test
    void theSameProfitWithOrWithoutAdvancesRecorded() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)));
        List<EmployeeAdvance> advances = List.of(
                new EmployeeAdvance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(1500), null));

        JobSummary without = calculator.calculate(job, List.of(), attendances, List.of());
        JobSummary with = calculator.calculate(job, List.of(), attendances, List.of(), advances);

        // Recording who was handed what cannot move the site's figures.
        assertThat(with.costExcludingVat()).isEqualByComparingTo(without.costExcludingVat());
        assertThat(with.profit()).isEqualByComparingTo(without.profit());
        assertThat(with.agreedFigureProfit()).isEqualByComparingTo(without.agreedFigureProfit());
    }

    @Test
    void takingMoreThanHasBeenEarnedShowsAsANegativeRemainder() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, helper, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(1000)));
        List<EmployeeAdvance> advances = List.of(
                new EmployeeAdvance(job, helper, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(1800), null));

        JobSummary summary = calculator.calculate(job, List.of(), attendances, List.of(), advances);
        EmployeeWageSummary row = summary.employeeWageSummaries().get(0);

        assertThat(row.remainingPayment()).isEqualByComparingTo("-800.00");
        assertThat(row.isAdvancedPastEarnings()).isTrue();
    }

    @Test
    void aManWhoTookAnAdvanceButHasNotWorkedYetStillGetsARow() {
        Job job = site();
        List<EmployeeAdvance> advances = List.of(
                new EmployeeAdvance(job, helper, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(1000), null));

        JobSummary summary = calculator.calculate(job, List.of(), List.of(), List.of(), advances);

        assertThat(summary.employeeWageSummaries()).hasSize(1);
        EmployeeWageSummary row = summary.employeeWageSummaries().get(0);
        assertThat(row.employeeName()).isEqualTo("Ali Çırak");
        assertThat(row.dayCount()).isEqualByComparingTo("0");
        assertThat(row.advanceTotal()).isEqualByComparingTo("1000.00");
        assertThat(row.remainingPayment()).isEqualByComparingTo("-1000.00");
    }

    @Test
    void severalAdvancesToTheSameManAddUp() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)),
                new Attendance(job, helper, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(1000)));
        List<EmployeeAdvance> advances = List.of(
                new EmployeeAdvance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(500), null),
                new EmployeeAdvance(job, master, LocalDate.of(2026, 9, 5), BigDecimal.valueOf(700), null),
                new EmployeeAdvance(job, helper, LocalDate.of(2026, 9, 5), BigDecimal.valueOf(300), null));

        JobSummary summary = calculator.calculate(job, List.of(), attendances, List.of(), advances);

        assertThat(AttendanceMath.totalAdvance(advances)).isEqualByComparingTo("1500.00");
        EmployeeWageSummary ali = byName(summary, "Ali Çırak");
        EmployeeWageSummary mehmet = byName(summary, "Mehmet Usta");
        assertThat(mehmet.advanceTotal()).isEqualByComparingTo("1200.00");
        assertThat(mehmet.remainingPayment()).isEqualByComparingTo("800.00");
        assertThat(ali.advanceTotal()).isEqualByComparingTo("300.00");
        assertThat(ali.remainingPayment()).isEqualByComparingTo("700.00");
    }

    @Test
    void anEmployeeWithNoAdvanceIsOwedEverythingHeEarned() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)));

        JobSummary summary = calculator.calculate(job, List.of(), attendances, List.of(), List.of());
        EmployeeWageSummary row = summary.employeeWageSummaries().get(0);

        assertThat(row.advanceTotal()).isNull();
        assertThat(row.remainingPayment()).isEqualByComparingTo("2000.00");
    }

    @Test
    void aManagerSeesTheDaysButNeitherTheWageNorTheAdvance() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)));
        List<EmployeeAdvance> advances = List.of(
                new EmployeeAdvance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(500), null));

        JobSummary summary = calculator.calculate(job, List.of(), attendances, List.of(), advances);
        EmployeeWageSummary masked = summary.employeeWageSummaries().get(0).withoutWages();

        assertThat(masked.dayCount()).isEqualByComparingTo("1");
        assertThat(masked.totalWage()).isNull();
        assertThat(masked.advanceTotal()).isNull();
        assertThat(masked.remainingPayment()).isNull();
    }

    private static EmployeeWageSummary byName(JobSummary summary, String name) {
        return summary.employeeWageSummaries().stream()
                .filter(row -> row.employeeName().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
