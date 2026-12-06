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
import com.electrician.tracker.dto.employee.EmployeeAccount;
import com.electrician.tracker.dto.employee.EmployeeAccount.Settlement;
import com.electrician.tracker.repository.employee.AttendanceRepository;
import com.electrician.tracker.repository.employee.EmployeePaymentRepository;
import com.electrician.tracker.repository.employee.EmployeeRepository;
import com.electrician.tracker.service.TestAccess;
import com.electrician.tracker.service.user.AccessControl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The personnel list as a wage ledger: worked, earned, taken, and what is
 * left to hand over.
 */
class EmployeeAccountTest {

    private final Customer customer = new Customer("Çamlık İnşaat", null, null, null, null);
    private final Job villa = new Job(customer, JobType.SITE, "Villa", null, LocalDate.of(2026, 9, 1), null,
            JobStatus.ACTIVE, null, null, false, null);

    private Employee serkan;
    private Employee ali;
    private Employee yeni;
    private EmployeeRepository employees;
    private AttendanceRepository attendances;
    private EmployeePaymentRepository payments;

    @BeforeEach
    void setUp() {
        // Totals are matched to people by id, as they are in the database.
        serkan = named(1L, "Serkan Yılmaz", "3000", true);
        ali = named(2L, "Ali Çırak", "1000", false);
        yeni = named(3L, "Yeni Eleman", "2000", false);
        employees = mock(EmployeeRepository.class);
        attendances = mock(AttendanceRepository.class);
        payments = mock(EmployeePaymentRepository.class);
        when(employees.findAll()).thenReturn(List.of(serkan, ali, yeni));
    }

    private static Employee named(Long id, String name, String wage, boolean master) {
        Employee employee = new Employee(name, new BigDecimal(wage), master, true);
        ReflectionTestUtils.setField(employee, "id", id);
        return employee;
    }

    private Attendance day(Employee who, int dayOfMonth, String wage) {
        return new Attendance(villa, who, LocalDate.of(2026, 9, dayOfMonth), new BigDecimal(wage));
    }

    private EmployeePayment payment(Employee who, int dayOfMonth, String amount, PaymentKind kind) {
        return new EmployeePayment(who, LocalDate.of(2026, 9, dayOfMonth), new BigDecimal(amount), kind, null);
    }

    private EmployeeService serviceFor(AccessControl access) {
        return new EmployeeService(employees, attendances, payments, access, TestAccess.masker(access));
    }

    private EmployeeAccount accountOf(List<EmployeeAccount> accounts, Employee who) {
        return accounts.stream()
                .filter(account -> account.employee() == who)
                .findFirst()
                .orElseThrow(() -> new AssertionError("satır yok: " + who.getName()));
    }

    @Test
    void whatIsLeftToPayIsEarnedLessTaken() {
        when(attendances.findAll()).thenReturn(List.of(
                day(serkan, 2, "3000"), day(serkan, 3, "3000"), day(serkan, 4, "3000")));
        when(payments.findAll()).thenReturn(List.of(payment(serkan, 3, "4000", PaymentKind.ADVANCE)));

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), serkan);

        assertThat(account.dayCount()).isEqualByComparingTo("3");
        assertThat(account.totalWage()).isEqualByComparingTo("9000.00");
        assertThat(account.advanceTotal()).isEqualByComparingTo("4000.00");
        assertThat(account.remainingPayment()).isEqualByComparingTo("5000.00");
        assertThat(account.settlement()).isEqualTo(Settlement.OWED);
    }

    @Test
    void aWageSettlementClosesTheBalanceJustAsAnAdvanceWould() {
        when(attendances.findAll()).thenReturn(List.of(
                day(serkan, 2, "3000"), day(serkan, 3, "3000"), day(serkan, 4, "3000")));
        when(payments.findAll()).thenReturn(List.of(
                payment(serkan, 3, "4000", PaymentKind.ADVANCE),
                payment(serkan, 30, "5000", PaymentKind.WAGE)));

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), serkan);

        // The two are kept apart — that is the whole point of the kind —
        // but both come off what he is owed.
        assertThat(account.totalWage()).isEqualByComparingTo("9000.00");
        assertThat(account.advanceTotal()).isEqualByComparingTo("4000.00");
        assertThat(account.wagePaidTotal()).isEqualByComparingTo("5000.00");
        assertThat(account.paidTotal()).isEqualByComparingTo("9000.00");
        assertThat(account.remainingPayment()).isEqualByComparingTo("0.00");
        assertThat(account.settlement()).isEqualTo(Settlement.SETTLED);
    }

    @Test
    void wagesPaidWithNoAdvanceLeaveTheAdvanceColumnEmpty() {
        when(attendances.findAll()).thenReturn(List.of(day(ali, 2, "1000")));
        when(payments.findAll()).thenReturn(List.of(payment(ali, 5, "1000", PaymentKind.WAGE)));

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), ali);

        assertThat(account.advanceTotal()).isNull();
        assertThat(account.wagePaidTotal()).isEqualByComparingTo("1000.00");
        assertThat(account.settlement()).isEqualTo(Settlement.SETTLED);
    }

    @Test
    void handingOverExactlyWhatWasEarnedReadsAsPaid() {
        when(attendances.findAll()).thenReturn(List.of(day(ali, 2, "1000"), day(ali, 3, "1000")));
        when(payments.findAll()).thenReturn(List.of(payment(ali, 5, "2000", PaymentKind.ADVANCE)));

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), ali);

        assertThat(account.remainingPayment()).isEqualByComparingTo("0.00");
        assertThat(account.settlement()).isEqualTo(Settlement.SETTLED);
    }

    @Test
    void takingMoreThanWasEarnedIsFlaggedRatherThanCalledPaid() {
        when(attendances.findAll()).thenReturn(List.of(day(ali, 2, "1000")));
        when(payments.findAll()).thenReturn(List.of(payment(ali, 2, "1800", PaymentKind.ADVANCE)));

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), ali);

        assertThat(account.remainingPayment()).isEqualByComparingTo("-800.00");
        assertThat(account.settlement()).isEqualTo(Settlement.OVERDRAWN);
    }

    @Test
    void aManWithNoDaysAndNoMoneyIsNotCalledPaid() {
        when(attendances.findAll()).thenReturn(List.of(day(serkan, 2, "3000")));
        when(payments.findAll()).thenReturn(List.of());

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), yeni);

        // He is on the list, at zero, and the status says so rather than "Ödendi".
        assertThat(account.dayCount()).isEqualByComparingTo("0");
        assertThat(account.totalWage()).isEqualByComparingTo("0.00");
        assertThat(account.advanceTotal()).isNull();
        assertThat(account.remainingPayment()).isEqualByComparingTo("0.00");
        assertThat(account.settlement()).isEqualTo(Settlement.NOTHING_YET);
    }

    @Test
    void everybodyGetsARowEvenWithNothingAgainstThem() {
        when(attendances.findAll()).thenReturn(List.of());
        when(payments.findAll()).thenReturn(List.of());

        assertThat(serviceFor(TestAccess.admin()).loadAccounts()).hasSize(3);
    }

    @Test
    void aManagerCountsTheDaysAndSeesNoneOfTheMoney() {
        when(attendances.findAll()).thenReturn(List.of(day(serkan, 2, "3000"), day(serkan, 3, "3000")));
        when(payments.findAll()).thenReturn(List.of(payment(serkan, 3, "1000", PaymentKind.ADVANCE)));

        EmployeeAccount account = accountOf(serviceFor(TestAccess.manager()).loadAccounts(), serkan);

        assertThat(account.dayCount()).isEqualByComparingTo("2");
        assertThat(account.totalWage()).isNull();
        assertThat(account.advanceTotal()).isNull();
        assertThat(account.remainingPayment()).isNull();
        assertThat(account.settlement()).isNull();
    }

    @Test
    void halfDaysCountAsHalfAndTheWageFollows() {
        Attendance half = new Attendance(villa, ali, LocalDate.of(2026, 9, 2), new BigDecimal("1000"));
        half.setDayFactor(new BigDecimal("0.5"));
        when(attendances.findAll()).thenReturn(List.of(half, day(ali, 3, "1000")));
        when(payments.findAll()).thenReturn(List.of());

        EmployeeAccount account = accountOf(serviceFor(TestAccess.admin()).loadAccounts(), ali);

        assertThat(account.dayCount()).isEqualByComparingTo("1.5");
        assertThat(account.totalWage()).isEqualByComparingTo("1500.00");
        assertThat(account.remainingPayment()).isEqualByComparingTo("1500.00");
    }
}
