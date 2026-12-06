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
 * What an advance does and — more importantly — what it must not do.
 *
 * <p>It is money paid against wages already earned, so it is never a second
 * cost. And it is handed to a man, not charged to a site, so a site's figures
 * cannot see it at all.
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

    private EmployeeAdvance advance(Employee who, int day, String amount) {
        return new EmployeeAdvance(who, LocalDate.of(2026, 9, day), new BigDecimal(amount), null);
    }

    @Test
    void anAdvanceIsSubtractedFromWhatTheManIsOwedNotAddedToTheCost() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)),
                new Attendance(job, master, LocalDate.of(2026, 9, 3), BigDecimal.valueOf(2000)),
                new Attendance(job, master, LocalDate.of(2026, 9, 4), BigDecimal.valueOf(2000)));

        List<EmployeeWageSummary> rows =
                AttendanceMath.summarizeByEmployee(attendances, List.of(advance(master, 3, "2500")));

        EmployeeWageSummary row = rows.get(0);
        assertThat(row.totalWage()).isEqualByComparingTo("6000.00");
        assertThat(row.advanceTotal()).isEqualByComparingTo("2500.00");
        assertThat(row.remainingPayment()).isEqualByComparingTo("3500.00");
        assertThat(row.isAdvancedPastEarnings()).isFalse();
    }

    @Test
    void aSiteNeverSeesAnAdvanceAtAll() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000)));

        JobSummary summary = calculator.calculate(job, List.of(), attendances, List.of());

        // The site's labour cost is what the sheet says was earned, full stop.
        assertThat(summary.attendanceTotal()).isEqualByComparingTo("2000.00");
        assertThat(summary.costExcludingVat()).isEqualByComparingTo("2000.00");
        assertThat(summary.agreedFigureProfit()).isEqualByComparingTo("498000.00");
        // And its per-employee rows carry no advance figure, because an
        // advance belongs to the man rather than to this job.
        assertThat(summary.employeeWageSummaries().get(0).advanceTotal()).isNull();
    }

    @Test
    void takingMoreThanHasBeenEarnedShowsAsANegativeRemainder() {
        Job job = site();
        List<Attendance> attendances = List.of(
                new Attendance(job, helper, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(1000)));

        EmployeeWageSummary row = AttendanceMath
                .summarizeByEmployee(attendances, List.of(advance(helper, 2, "1800"))).get(0);

        assertThat(row.remainingPayment()).isEqualByComparingTo("-800.00");
        assertThat(row.isAdvancedPastEarnings()).isTrue();
    }

    @Test
    void aManWhoTookAnAdvanceButHasNotWorkedYetStillGetsARow() {
        List<EmployeeWageSummary> rows =
                AttendanceMath.summarizeByEmployee(List.of(), List.of(advance(helper, 2, "1000")));

        assertThat(rows).hasSize(1);
        EmployeeWageSummary row = rows.get(0);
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
                advance(master, 2, "500"), advance(master, 5, "700"), advance(helper, 5, "300"));

        List<EmployeeWageSummary> rows = AttendanceMath.summarizeByEmployee(attendances, advances);

        assertThat(AttendanceMath.totalAdvance(advances)).isEqualByComparingTo("1500.00");
        assertThat(byName(rows, "Mehmet Usta").advanceTotal()).isEqualByComparingTo("1200.00");
        assertThat(byName(rows, "Mehmet Usta").remainingPayment()).isEqualByComparingTo("800.00");
        assertThat(byName(rows, "Ali Çırak").advanceTotal()).isEqualByComparingTo("300.00");
        assertThat(byName(rows, "Ali Çırak").remainingPayment()).isEqualByComparingTo("700.00");
    }

    @Test
    void anEmployeeWithNoAdvanceIsOwedEverythingHeEarned() {
        Job job = site();
        EmployeeWageSummary row = AttendanceMath.summarizeByEmployee(
                List.of(new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000))),
                List.of()).get(0);

        assertThat(row.advanceTotal()).isNull();
        assertThat(row.remainingPayment()).isEqualByComparingTo("2000.00");
    }

    @Test
    void aManagerSeesTheDaysButNeitherTheWageNorTheAdvance() {
        Job job = site();
        EmployeeWageSummary masked = AttendanceMath.summarizeByEmployee(
                List.of(new Attendance(job, master, LocalDate.of(2026, 9, 2), BigDecimal.valueOf(2000))),
                List.of(advance(master, 2, "500"))).get(0).withoutWages();

        assertThat(masked.dayCount()).isEqualByComparingTo("1");
        assertThat(masked.totalWage()).isNull();
        assertThat(masked.advanceTotal()).isNull();
        assertThat(masked.remainingPayment()).isNull();
    }

    private static EmployeeWageSummary byName(List<EmployeeWageSummary> rows, String name) {
        return rows.stream().filter(row -> row.employeeName().equals(name)).findFirst().orElseThrow();
    }
}
