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
import com.electrician.tracker.domain.employee.EmployeeAdvance;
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
     * them. A worker who has taken an advance but not yet worked a day still
     * gets a row: he is owed a negative amount, which is exactly the thing the
     * site foreman needs to see.
     */
    public static List<EmployeeWageSummary> summarizeByEmployee(List<Attendance> attendances,
            List<EmployeeAdvance> advances) {
        // Keyed by entity reference: within one persistence context there is a
        // single instance per row, and this also works for unsaved entities.
        Map<Employee, List<Attendance>> byEmployee = groupBy(attendances, Attendance::getEmployee);
        Map<Employee, BigDecimal> advanceByEmployee = advanceTotals(advances);
        List<EmployeeWageSummary> summaries = new java.util.ArrayList<>();
        for (Map.Entry<Employee, List<Attendance>> entry : byEmployee.entrySet()) {
            summaries.add(toSummary(entry.getKey(), entry.getValue(),
                    advanceByEmployee.getOrDefault(entry.getKey(), null)));
        }
        for (Map.Entry<Employee, BigDecimal> entry : advanceByEmployee.entrySet()) {
            if (!byEmployee.containsKey(entry.getKey())) {
                summaries.add(toSummary(entry.getKey(), List.of(), entry.getValue()));
            }
        }
        return summaries.stream()
                .sorted(Comparator.comparing(EmployeeWageSummary::employeeName, Collator.getInstance(TURKISH)))
                .toList();
    }

    /** What each man has been handed on this site; absent when he has taken none. */
    public static Map<Employee, BigDecimal> advanceTotals(List<EmployeeAdvance> advances) {
        Map<Employee, BigDecimal> totals = new LinkedHashMap<>();
        for (EmployeeAdvance advance : advances) {
            totals.merge(advance.getEmployee(), advance.getAmount(), BigDecimal::add);
        }
        totals.replaceAll((employee, total) -> scale(total));
        return totals;
    }

    /** Every advance on this site added up. */
    public static BigDecimal totalAdvance(List<EmployeeAdvance> advances) {
        return scale(advances.stream().map(EmployeeAdvance::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    static <K> Map<K, List<Attendance>> groupBy(List<Attendance> attendances, Function<Attendance, K> key) {
        Map<K, List<Attendance>> groups = new LinkedHashMap<>();
        for (Attendance attendance : attendances) {
            groups.computeIfAbsent(key.apply(attendance), k -> new java.util.ArrayList<>()).add(attendance);
        }
        return groups;
    }

    private static EmployeeWageSummary toSummary(Employee employee, List<Attendance> rows, BigDecimal advance) {
        BigDecimal days = dayCount(rows);
        BigDecimal total = totalWage(rows);
        return new EmployeeWageSummary(employee.getId(), employee.getName(), employee.isMaster(), days,
                averageWage(total, days), total, advance, workedDays(rows));
    }

    static BigDecimal factorOf(Attendance attendance) {
        return attendance.getDayFactor() == null ? FULL_DAY : attendance.getDayFactor();
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
