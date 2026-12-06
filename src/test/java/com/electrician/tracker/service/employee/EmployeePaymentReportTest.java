package com.electrician.tracker.service.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.customer.Customer;
import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeePayment;
import com.electrician.tracker.domain.employee.PaymentKind;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobStatus;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.dto.employee.PaymentOverview;
import com.electrician.tracker.dto.employee.EmployeeAttendanceReport;
import com.electrician.tracker.dto.employee.EmployeeJobAttendance;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.repository.employee.AttendanceRepository;
import com.electrician.tracker.repository.employee.EmployeePaymentRepository;
import com.electrician.tracker.repository.employee.EmployeeRepository;
import com.electrician.tracker.repository.job.JobRepository;
import com.electrician.tracker.service.TestAccess;
import com.electrician.tracker.service.user.AccessControl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What the personnel screen is for: not how many days a man worked, but what
 * is left to hand him once the advances he has already taken come off — and,
 * across every job, who has had how much.
 */
class EmployeePaymentReportTest {

    private static final Long MEHMET_ID = 1L;
    private static final LocalDate FROM = LocalDate.of(2026, 9, 1);
    private static final LocalDate TO = LocalDate.of(2026, 9, 30);

    private final Customer customer = new Customer("Çamlık İnşaat", null, null, null, null);
    private final Employee mehmet = new Employee("Mehmet Usta", BigDecimal.valueOf(2000), true, true);
    private final Employee ali = new Employee("Ali Çırak", BigDecimal.valueOf(1000), false, true);
    private final Job villa = site("Villa");
    private final Job dukkan = site("Dükkan");

    private AttendanceRepository attendanceRepository;
    private EmployeePaymentRepository paymentRepository;

    private Job site(String name) {
        return new Job(customer, JobType.SITE, name, null, FROM, null, JobStatus.ACTIVE, null, null, false, null);
    }

    @BeforeEach
    void setUp() {
        attendanceRepository = mock(AttendanceRepository.class);
        paymentRepository = mock(EmployeePaymentRepository.class);
    }

    private AttendanceService serviceFor(AccessControl access) {
        return new AttendanceService(attendanceRepository, paymentRepository, mock(JobRepository.class),
                mock(EmployeeRepository.class), access, TestAccess.masker(access));
    }

    private AttendanceService admin() {
        return serviceFor(TestAccess.admin());
    }

    private Attendance day(Job job, Employee who, int dayOfMonth, String wage) {
        return new Attendance(job, who, LocalDate.of(2026, 9, dayOfMonth), new BigDecimal(wage));
    }

    private EmployeePayment payment(Employee who, int dayOfMonth, String amount, PaymentKind kind) {
        return new EmployeePayment(who, LocalDate.of(2026, 9, dayOfMonth), new BigDecimal(amount), kind, null);
    }

    private EmployeeAttendanceReport reportWith(List<Attendance> days, List<EmployeePayment> advances,
            AttendanceService service) {
        when(attendanceRepository.findForEmployeeBetween(MEHMET_ID, FROM, TO)).thenReturn(days);
        when(paymentRepository.findForEmployeeBetween(MEHMET_ID, FROM, TO)).thenReturn(advances);
        return service.reportForEmployee(MEHMET_ID, FROM, TO);
    }

    @Test
    void anAdvanceShowsOnTheJobItWasPaidOnAndComesOffWhatIsOwed() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 2, "2000"), day(villa, mehmet, 3, "2000"),
                        day(dukkan, mehmet, 10, "2000")),
                List.of(payment(mehmet, 4, "2500", PaymentKind.ADVANCE)), admin());

        assertThat(report.totalWage()).isEqualByComparingTo("6000.00");
        assertThat(report.advanceTotal()).isEqualByComparingTo("2500.00");
        assertThat(report.remainingPayment()).isEqualByComparingTo("3500.00");
        assertThat(report.isAdvancedPastEarnings()).isFalse();
        assertThat(report.payments()).hasSize(1);
        assertThat(report.payments().get(0).employeeName()).isEqualTo("Mehmet Usta");

        // The jobs say what each earned and nothing about the advance: it was
        // handed to the man, and no job can claim a share of it.
        assertThat(jobNamed(report, "Villa").totalWage()).isEqualByComparingTo("4000.00");
        assertThat(jobNamed(report, "Dükkan").totalWage()).isEqualByComparingTo("2000.00");
    }

    @Test
    void anAdvanceBiggerThanTheWeekLeavesHimOwingItBack() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 2, "2000")),
                List.of(payment(mehmet, 20, "3000", PaymentKind.ADVANCE)), admin());

        // One job worked, and the advance sits above the whole range, not on it.
        assertThat(report.jobs()).hasSize(1);
        assertThat(report.totalWage()).isEqualByComparingTo("2000.00");
        assertThat(report.advanceTotal()).isEqualByComparingTo("3000.00");
        assertThat(report.remainingPayment()).isEqualByComparingTo("-1000.00");
        assertThat(report.isAdvancedPastEarnings()).isTrue();
    }

    @Test
    void recordingAnAdvanceDoesNotChangeWhatHeEarned() {
        List<Attendance> days = List.of(day(villa, mehmet, 2, "2000"), day(villa, mehmet, 3, "2000"));
        EmployeeAttendanceReport without = reportWith(days, List.of(), admin());
        EmployeeAttendanceReport with = reportWith(days, List.of(payment(mehmet, 3, "1500", PaymentKind.ADVANCE)), admin());

        assertThat(with.totalWage()).isEqualByComparingTo(without.totalWage());
        assertThat(with.dayCount()).isEqualByComparingTo(without.dayCount());
        assertThat(jobNamed(with, "Villa").totalWage())
                .isEqualByComparingTo(jobNamed(without, "Villa").totalWage());
    }

    @Test
    void recordingAnAdvanceAddsNoJobToTheList() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 20, "2000")),
                List.of(payment(mehmet, 5, "1000", PaymentKind.ADVANCE)), admin());

        // An advance is not work; it cannot put a job on the sheet.
        assertThat(report.jobs()).hasSize(1);
        assertThat(report.jobs().get(0).jobLabel()).contains("Villa");
    }

    @Test
    void aManagerSeesTheDaysButNeitherTheWagesNorTheAdvances() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 2, "2000")),
                List.of(payment(mehmet, 3, "1500", PaymentKind.ADVANCE)), serviceFor(TestAccess.manager()));

        assertThat(report.dayCount()).isEqualByComparingTo("1");
        assertThat(report.totalWage()).isNull();
        assertThat(report.advanceTotal()).isNull();
        assertThat(report.remainingPayment()).isNull();
        assertThat(report.payments()).isEmpty();
        assertThat(report.hasPayments()).isFalse();
        assertThat(jobNamed(report, "Villa").totalWage()).isNull();
    }

    @Test
    void theRangeOverviewListsEveryoneWithDaysOrAnAdvance() {
        when(attendanceRepository.findAllBetween(FROM, TO))
                .thenReturn(List.of(day(villa, mehmet, 2, "2000"), day(villa, mehmet, 3, "2000")));
        when(paymentRepository.findAllBetween(FROM, TO))
                .thenReturn(List.of(payment(mehmet, 4, "1000", PaymentKind.ADVANCE), payment(ali, 6, "1800", PaymentKind.ADVANCE)));

        PaymentOverview overview = admin().advanceOverview(FROM, TO);

        assertThat(overview.totalWage()).isEqualByComparingTo("4000.00");
        assertThat(overview.totalAdvance()).isEqualByComparingTo("2800.00");
        assertThat(overview.totalRemaining()).isEqualByComparingTo("1200.00");
        assertThat(overview.payments()).hasSize(2);
        assertThat(overview.employees()).hasSize(2);

        // Ali worked no days anywhere but was handed 1.800, so he owes it back.
        EmployeeWageSummary aliRow = personNamed(overview, "Ali Çırak");
        assertThat(aliRow.dayCount()).isEqualByComparingTo("0");
        assertThat(aliRow.advanceTotal()).isEqualByComparingTo("1800.00");
        assertThat(aliRow.remainingPayment()).isEqualByComparingTo("-1800.00");
        assertThat(overview.hasOverdrawnEmployee()).isTrue();

        EmployeeWageSummary mehmetRow = personNamed(overview, "Mehmet Usta");
        assertThat(mehmetRow.remainingPayment()).isEqualByComparingTo("3000.00");
    }

    @Test
    void aManagerGetsNoPaymentOverviewAtAll() {
        PaymentOverview overview = serviceFor(TestAccess.manager()).advanceOverview(FROM, TO);

        assertThat(overview.employees()).isEmpty();
        assertThat(overview.payments()).isEmpty();
        assertThat(overview.totalWage()).isNull();
        assertThat(overview.totalRemaining()).isNull();
        assertThat(overview.hasOverdrawnEmployee()).isFalse();
    }

    private static EmployeeJobAttendance jobNamed(EmployeeAttendanceReport report, String name) {
        return report.jobs().stream()
                .filter(job -> job.jobLabel().contains(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("satır yok: " + name));
    }

    private static EmployeeWageSummary personNamed(PaymentOverview overview, String name) {
        return overview.employees().stream()
                .filter(row -> row.employeeName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("satır yok: " + name));
    }
}
