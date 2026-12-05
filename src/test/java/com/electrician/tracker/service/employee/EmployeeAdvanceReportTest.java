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
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobStatus;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.dto.employee.AdvanceOverview;
import com.electrician.tracker.dto.employee.EmployeeAttendanceReport;
import com.electrician.tracker.dto.employee.EmployeeJobAttendance;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.repository.employee.AttendanceRepository;
import com.electrician.tracker.repository.employee.EmployeeAdvanceRepository;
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
class EmployeeAdvanceReportTest {

    private static final Long MEHMET_ID = 1L;
    private static final LocalDate FROM = LocalDate.of(2026, 9, 1);
    private static final LocalDate TO = LocalDate.of(2026, 9, 30);

    private final Customer customer = new Customer("Çamlık İnşaat", null, null, null, null);
    private final Employee mehmet = new Employee("Mehmet Usta", BigDecimal.valueOf(2000), true, true);
    private final Employee ali = new Employee("Ali Çırak", BigDecimal.valueOf(1000), false, true);
    private final Job villa = site("Villa");
    private final Job dukkan = site("Dükkan");

    private AttendanceRepository attendanceRepository;
    private EmployeeAdvanceRepository advanceRepository;

    private Job site(String name) {
        return new Job(customer, JobType.SITE, name, null, FROM, null, JobStatus.ACTIVE, null, null, false, null);
    }

    @BeforeEach
    void setUp() {
        attendanceRepository = mock(AttendanceRepository.class);
        advanceRepository = mock(EmployeeAdvanceRepository.class);
    }

    private AttendanceService serviceFor(AccessControl access) {
        return new AttendanceService(attendanceRepository, advanceRepository, mock(JobRepository.class),
                mock(EmployeeRepository.class), access, TestAccess.masker(access));
    }

    private AttendanceService admin() {
        return serviceFor(TestAccess.admin());
    }

    private Attendance day(Job job, Employee who, int dayOfMonth, String wage) {
        return new Attendance(job, who, LocalDate.of(2026, 9, dayOfMonth), new BigDecimal(wage));
    }

    private EmployeeAdvance advance(Job job, Employee who, int dayOfMonth, String amount) {
        return new EmployeeAdvance(job, who, LocalDate.of(2026, 9, dayOfMonth), new BigDecimal(amount), null);
    }

    private EmployeeAttendanceReport reportWith(List<Attendance> days, List<EmployeeAdvance> advances,
            AttendanceService service) {
        when(attendanceRepository.findForEmployeeBetween(MEHMET_ID, FROM, TO)).thenReturn(days);
        when(advanceRepository.findForEmployeeBetween(MEHMET_ID, FROM, TO)).thenReturn(advances);
        return service.reportForEmployee(MEHMET_ID, FROM, TO);
    }

    @Test
    void anAdvanceShowsOnTheJobItWasPaidOnAndComesOffWhatIsOwed() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 2, "2000"), day(villa, mehmet, 3, "2000"),
                        day(dukkan, mehmet, 10, "2000")),
                List.of(advance(villa, mehmet, 4, "2500")), admin());

        assertThat(report.totalWage()).isEqualByComparingTo("6000.00");
        assertThat(report.advanceTotal()).isEqualByComparingTo("2500.00");
        assertThat(report.remainingPayment()).isEqualByComparingTo("3500.00");
        assertThat(report.isAdvancedPastEarnings()).isFalse();
        assertThat(report.advances()).hasSize(1);
        assertThat(report.advances().get(0).jobLabel()).contains("Villa");

        // The advance belongs to the Villa line, not to the Dükkan line.
        EmployeeJobAttendance villaLine = jobNamed(report, "Villa");
        EmployeeJobAttendance dukkanLine = jobNamed(report, "Dükkan");
        assertThat(villaLine.totalWage()).isEqualByComparingTo("4000.00");
        assertThat(villaLine.advanceTotal()).isEqualByComparingTo("2500.00");
        assertThat(villaLine.remainingPayment()).isEqualByComparingTo("1500.00");
        assertThat(dukkanLine.advanceTotal()).isNull();
        assertThat(dukkanLine.remainingPayment()).isEqualByComparingTo("2000.00");
    }

    @Test
    void aJobWhereHeTookMoneyButWorkedNoDaysStillAppears() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 2, "2000")),
                List.of(advance(dukkan, mehmet, 20, "3000")), admin());

        EmployeeJobAttendance dukkanLine = jobNamed(report, "Dükkan");
        assertThat(dukkanLine.isAdvanceOnly()).isTrue();
        assertThat(dukkanLine.dayCount()).isEqualByComparingTo("0");
        assertThat(dukkanLine.advanceTotal()).isEqualByComparingTo("3000.00");
        assertThat(dukkanLine.remainingPayment()).isEqualByComparingTo("-3000.00");
        assertThat(dukkanLine.isAdvancedPastEarnings()).isTrue();
        // Money out with nothing earned against it is money he owes back.
        assertThat(report.remainingPayment()).isEqualByComparingTo("-1000.00");
        assertThat(report.isAdvancedPastEarnings()).isTrue();
    }

    @Test
    void recordingAnAdvanceDoesNotChangeWhatHeEarned() {
        List<Attendance> days = List.of(day(villa, mehmet, 2, "2000"), day(villa, mehmet, 3, "2000"));
        EmployeeAttendanceReport without = reportWith(days, List.of(), admin());
        EmployeeAttendanceReport with = reportWith(days, List.of(advance(villa, mehmet, 3, "1500")), admin());

        assertThat(with.totalWage()).isEqualByComparingTo(without.totalWage());
        assertThat(with.dayCount()).isEqualByComparingTo(without.dayCount());
        assertThat(jobNamed(with, "Villa").totalWage())
                .isEqualByComparingTo(jobNamed(without, "Villa").totalWage());
    }

    @Test
    void jobsAreOrderedByTheFirstThingThatHappenedOnThem() {
        // Villa worked on the 20th; the Dükkan advance was handed over on the 5th.
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 20, "2000")),
                List.of(advance(dukkan, mehmet, 5, "1000")), admin());

        assertThat(report.jobs()).extracting(EmployeeJobAttendance::jobLabel)
                .satisfiesExactly(first -> assertThat(first).contains("Dükkan"),
                        second -> assertThat(second).contains("Villa"));
    }

    @Test
    void aManagerSeesTheDaysButNeitherTheWagesNorTheAdvances() {
        EmployeeAttendanceReport report = reportWith(
                List.of(day(villa, mehmet, 2, "2000")),
                List.of(advance(villa, mehmet, 3, "1500")), serviceFor(TestAccess.manager()));

        assertThat(report.dayCount()).isEqualByComparingTo("1");
        assertThat(report.totalWage()).isNull();
        assertThat(report.advanceTotal()).isNull();
        assertThat(report.remainingPayment()).isNull();
        assertThat(report.advances()).isEmpty();
        assertThat(report.hasAdvances()).isFalse();
        assertThat(jobNamed(report, "Villa").advanceTotal()).isNull();
    }

    @Test
    void theRangeOverviewListsEveryoneWithDaysOrAnAdvance() {
        when(attendanceRepository.findAllBetween(FROM, TO))
                .thenReturn(List.of(day(villa, mehmet, 2, "2000"), day(villa, mehmet, 3, "2000")));
        when(advanceRepository.findAllBetween(FROM, TO))
                .thenReturn(List.of(advance(villa, mehmet, 4, "1000"), advance(dukkan, ali, 6, "1800")));

        AdvanceOverview overview = admin().advanceOverview(FROM, TO);

        assertThat(overview.totalWage()).isEqualByComparingTo("4000.00");
        assertThat(overview.totalAdvance()).isEqualByComparingTo("2800.00");
        assertThat(overview.totalRemaining()).isEqualByComparingTo("1200.00");
        assertThat(overview.advances()).hasSize(2);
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
    void aManagerGetsNoAdvanceOverviewAtAll() {
        AdvanceOverview overview = serviceFor(TestAccess.manager()).advanceOverview(FROM, TO);

        assertThat(overview.employees()).isEmpty();
        assertThat(overview.advances()).isEmpty();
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

    private static EmployeeWageSummary personNamed(AdvanceOverview overview, String name) {
        return overview.employees().stream()
                .filter(row -> row.employeeName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("satır yok: " + name));
    }
}
