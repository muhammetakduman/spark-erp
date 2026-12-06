package com.electrician.tracker.service.employee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Collator;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeePayment;
import com.electrician.tracker.domain.employee.PaymentKind;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.dto.employee.WorkedDay;

/**
 * Attendance arithmetic in one place. The daily wage is a FULL-day wage, so
 * a row earns dailyWage × dayFactor, and a day count is always the sum of
 * day factors, never a row count.
 */
public final class AttendanceMath {

    public static final BigDecimal HALF_DAY = new BigDecimal("0.5");
    public static final BigDecimal FULL_DAY = BigDecimal.ONE;
    private static final Set<BigDecimal> ALLOWED_FACTORS = Set.of(HALF_DAY, FULL_DAY);
    private static final int MONEY_SCALE = 2;
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private AttendanceMath() {
    }

    public static boolean isAllowedFactor(BigDecimal factor) {
        return factor != null && ALLOWED_FACTORS.stream().anyMatch(allowed -> allowed.compareTo(factor) == 0);
    }

    public static BigDecimal wageAmount(Attendance attendance) {
        return attendance.getDailyWage().multiply(factorOf(attendance));
    }

    public static BigDecimal dayCount(List<Attendance> attendances) {
        return attendances.stream().map(AttendanceMath::factorOf).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static BigDecimal totalWage(List<Attendance> attendances) {
        return scale(attendances.stream().map(AttendanceMath::wageAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Average full-day wage: total / days; zero when there are no days. */
    public static BigDecimal averageWage(BigDecimal totalWage, BigDecimal dayCount) {
        if (dayCount.signum() == 0) {
            return scale(BigDecimal.ZERO);
        }
        return totalWage.divide(dayCount, MONEY_SCALE, RoundingMode.HALF_UP);
    }

    public static List<WorkedDay> workedDays(List<Attendance> attendances) {
        return attendances.stream()
                .sorted(Comparator.comparing(Attendance::getAttendanceDate))
                .map(a -> new WorkedDay(a.getAttendanceDate(), factorOf(a)))
                .toList();
    }

    /** Per-employee totals, sorted by name in Turkish alphabetical order (Ç after C, not after Z). */
    public static List<EmployeeWageSummary> summarizeByEmployee(List<Attendance> attendances) {
        return summarizeByEmployee(attendances, List.of());
    }

    /**
     * Per-employee totals with what each man has already been handed against
     * them, advances and wages counted separately. A worker who has been paid
     * but not yet worked a day still gets a row: he is owed a negative amount,
     * which is exactly the thing worth seeing.
     */
    public static List<EmployeeWageSummary> summarizeByEmployee(List<Attendance> attendances,
            List<EmployeePayment> payments) {
        // Keyed by entity reference: within one persistence context there is a
        // single instance per row, and this also works for unsaved entities.
        Map<Employee, List<Attendance>> byEmployee = groupBy(attendances, Attendance::getEmployee);
        Map<Employee, BigDecimal> advances = totalsByEmployee(payments, PaymentKind.ADVANCE);
        Map<Employee, BigDecimal> wages = totalsByEmployee(payments, PaymentKind.WAGE);
        List<EmployeeWageSummary> summaries = new java.util.ArrayList<>();
        for (Map.Entry<Employee, List<Attendance>> entry : byEmployee.entrySet()) {
            summaries.add(toSummary(entry.getKey(), entry.getValue(),
                    advances.get(entry.getKey()), wages.get(entry.getKey())));
        }
        for (Employee paid : paidButAbsent(byEmployee, advances, wages)) {
            summaries.add(toSummary(paid, List.of(), advances.get(paid), wages.get(paid)));
        }
        return summaries.stream()
                .sorted(Comparator.comparing(EmployeeWageSummary::employeeName, Collator.getInstance(TURKISH)))
                .toList();
    }

    /** Men who have taken money in this set but worked none of its days. */
    private static List<Employee> paidButAbsent(Map<Employee, List<Attendance>> worked,
            Map<Employee, BigDecimal> advances, Map<Employee, BigDecimal> wages) {
        Map<Employee, BigDecimal> everyone = new LinkedHashMap<>(advances);
        everyone.putAll(wages);
        return everyone.keySet().stream().filter(employee -> !worked.containsKey(employee)).toList();
    }

    /** What each man has been handed of one kind; absent when he has had none. */
    public static Map<Employee, BigDecimal> totalsByEmployee(List<EmployeePayment> payments, PaymentKind kind) {
        Map<Employee, BigDecimal> totals = new LinkedHashMap<>();
        for (EmployeePayment payment : payments) {
            if (payment.getKind() == kind) {
                totals.merge(payment.getEmployee(), payment.getAmount(), BigDecimal::add);
            }
        }
        totals.replaceAll((employee, total) -> scale(total));
        return totals;
    }

    /** Every payment of one kind added up. */
    public static BigDecimal total(List<EmployeePayment> payments, PaymentKind kind) {
        return scale(payments.stream()
                .filter(payment -> payment.getKind() == kind)
                .map(EmployeePayment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Everything handed over, of either kind. */
    public static BigDecimal totalPaid(List<EmployeePayment> payments) {
        return scale(payments.stream().map(EmployeePayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    static <K> Map<K, List<Attendance>> groupBy(List<Attendance> attendances, Function<Attendance, K> key) {
        Map<K, List<Attendance>> groups = new LinkedHashMap<>();
        for (Attendance attendance : attendances) {
            groups.computeIfAbsent(key.apply(attendance), k -> new java.util.ArrayList<>()).add(attendance);
        }
        return groups;
    }

    private static EmployeeWageSummary toSummary(Employee employee, List<Attendance> rows, BigDecimal advance,
            BigDecimal wagePaid) {
        BigDecimal days = dayCount(rows);
        BigDecimal total = totalWage(rows);
        return new EmployeeWageSummary(employee.getId(), employee.getName(), employee.isMaster(), days,
                averageWage(total, days), total, advance, wagePaid, workedDays(rows));
    }

    static BigDecimal factorOf(Attendance attendance) {
        return attendance.getDayFactor() == null ? FULL_DAY : attendance.getDayFactor();
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
