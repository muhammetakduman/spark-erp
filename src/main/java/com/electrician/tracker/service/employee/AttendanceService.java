package com.electrician.tracker.service.employee;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.dto.common.BulkDeletionResult;
import com.electrician.tracker.dto.employee.AdvanceOverview;
import com.electrician.tracker.dto.employee.AttendanceConflict;
import com.electrician.tracker.dto.employee.AttendanceEntry;
import com.electrician.tracker.dto.employee.AttendanceMatrix;
import com.electrician.tracker.dto.employee.AttendancePreview;
import com.electrician.tracker.dto.employee.AttendanceSaveResult;
import com.electrician.tracker.dto.employee.EmployeeAdvanceLine;
import com.electrician.tracker.dto.employee.EmployeeAttendanceReport;
import com.electrician.tracker.dto.employee.EmployeeJobAttendance;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.repository.employee.AttendanceRepository;
import com.electrician.tracker.repository.employee.EmployeeAdvanceRepository;
import com.electrician.tracker.repository.employee.EmployeeRepository;
import com.electrician.tracker.repository.job.JobRepository;
import com.electrician.tracker.service.exception.NotFoundException;
import com.electrician.tracker.service.exception.ValidationException;
import com.electrician.tracker.service.job.JobLabels;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.service.user.FinancialDataMasker;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Attendance ("puantaj"): every worked day is its own row, for any job type
 * and status. Batches expand to one row per date × employee. A MANAGER never
 * sees or sets wages: their rows take each employee's default wage and their
 * edits keep the stored wage. Only an ADMIN deletes rows.
 */
@Service
public class AttendanceService {

    private static final long MAX_RANGE_DAYS = 366;

    private final AttendanceRepository attendanceRepository;
    private final EmployeeAdvanceRepository advanceRepository;
    private final JobRepository jobRepository;
    private final EmployeeRepository employeeRepository;
    private final AccessControl accessControl;
    private final FinancialDataMasker masker;

    public AttendanceService(AttendanceRepository attendanceRepository,
            EmployeeAdvanceRepository advanceRepository, JobRepository jobRepository,
            EmployeeRepository employeeRepository, AccessControl accessControl, FinancialDataMasker masker) {
        this.attendanceRepository = attendanceRepository;
        this.advanceRepository = advanceRepository;
        this.jobRepository = jobRepository;
        this.employeeRepository = employeeRepository;
        this.accessControl = accessControl;
        this.masker = masker;
    }

    @Transactional(readOnly = true)
    public List<Attendance> findByJob(Long jobId) {
        return masker.maskAttendances(attendanceRepository.findByJobIdOrderByAttendanceDateAsc(jobId));
    }

    /** Dates from {@code from} to {@code to} inclusive, optionally skipping weekend days. */
    public List<LocalDate> expandDates(LocalDate from, LocalDate to, boolean skipSaturday, boolean skipSunday) {
        if (from == null || to == null) {
            throw new ValidationException("error.attendance.date.required");
        }
        if (to.isBefore(from)) {
            throw new ValidationException("error.attendance.range.endBeforeStart");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_RANGE_DAYS) {
            throw new ValidationException("error.attendance.range.tooLong");
        }
        return from.datesUntil(to.plusDays(1))
                .filter(date -> !(skipSaturday && date.getDayOfWeek() == DayOfWeek.SATURDAY))
                .filter(date -> !(skipSunday && date.getDayOfWeek() == DayOfWeek.SUNDAY))
                .toList();
    }

    public AttendancePreview preview(List<LocalDate> dates, List<AttendanceEntry> entries) {
        BigDecimal dateCount = BigDecimal.valueOf(dates.size());
        BigDecimal factorPerDate = BigDecimal.ZERO;
        BigDecimal amountPerDate = BigDecimal.ZERO;
        for (AttendanceEntry entry : entries) {
            BigDecimal factor = factorOf(entry);
            factorPerDate = factorPerDate.add(factor);
            if (entry.dailyWage() != null) {
                amountPerDate = amountPerDate.add(entry.dailyWage().multiply(factor));
            }
        }
        BigDecimal amount = accessControl.canViewFinancials() ? amountPerDate.multiply(dateCount) : null;
        return new AttendancePreview(dates.size(), entries.size(), factorPerDate.multiply(dateCount), amount);
    }

    /**
     * Entries the batch would place on employees already recorded on another
     * job that day, with the day-factor total the date would reach.
     */
    @Transactional(readOnly = true)
    public List<AttendanceConflict> findConflicts(Long jobId, List<LocalDate> dates, List<AttendanceEntry> entries) {
        if (dates.isEmpty() || entries.isEmpty()) {
            return List.of();
        }
        Map<Long, BigDecimal> newFactorByEmployee = entries.stream()
                .collect(Collectors.toMap(AttendanceEntry::employeeId, AttendanceService::factorOf, BigDecimal::add));
        List<Attendance> others = attendanceRepository.findOnOtherJobs(jobId, newFactorByEmployee.keySet(), dates);
        Map<String, BigDecimal> otherFactorByDay = others.stream().collect(Collectors.toMap(
                a -> key(a.getEmployee().getId(), a.getAttendanceDate()), AttendanceMath::factorOf, BigDecimal::add));
        return others.stream()
                .map(a -> new AttendanceConflict(a.getEmployee().getName(), a.getAttendanceDate(),
                        JobLabels.full(a.getJob()),
                        otherFactorByDay.get(key(a.getEmployee().getId(), a.getAttendanceDate()))
                                .add(newFactorByEmployee.get(a.getEmployee().getId()))))
                .toList();
    }

    /** Dates outside the job's start–end range (warned, not blocked); an open end never limits. */
    @Transactional(readOnly = true)
    public List<LocalDate> findDatesOutsideJob(Long jobId, List<LocalDate> dates) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("error.job.notFound"));
        return dates.stream()
                .filter(date -> (job.getStartDate() != null && date.isBefore(job.getStartDate()))
                        || (job.getEndDate() != null && date.isAfter(job.getEndDate())))
                .sorted()
                .toList();
    }

    /** Whether changing a row's day factor would put its employee over one full day on that date. */
    @Transactional(readOnly = true)
    public boolean exceedsFullDayAfterUpdate(Long id, BigDecimal newDayFactor) {
        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("error.attendance.notFound"));
        BigDecimal others = AttendanceMath.dayCount(attendanceRepository
                .findByEmployeeIdAndAttendanceDate(attendance.getEmployee().getId(), attendance.getAttendanceDate())
                .stream()
                .filter(other -> !other.getId().equals(id))
                .toList());
        return others.add(newDayFactor).compareTo(AttendanceMath.FULL_DAY) > 0;
    }

    /**
     * Creates one row per date × employee. Rows already present for the same
     * job, employee and date are skipped silently and counted.
     */
    @Transactional
    public AttendanceSaveResult saveBatch(Long jobId, List<LocalDate> dates, List<AttendanceEntry> requested) {
        validateSelection(dates, requested);
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("error.job.notFound"));
        Map<Long, Employee> employees = loadEmployees(requested);
        List<AttendanceEntry> entries = withAllowedWages(requested, employees);
        validateEntries(entries);
        Set<String> existingKeys = attendanceRepository.findByJobAndDates(jobId, dates).stream()
                .map(a -> key(a.getEmployee().getId(), a.getAttendanceDate()))
                .collect(Collectors.toSet());

        List<Attendance> toCreate = new ArrayList<>();
        int skipped = 0;
        for (LocalDate date : dates) {
            for (AttendanceEntry entry : entries) {
                if (existingKeys.contains(key(entry.employeeId(), date))) {
                    skipped++;
                } else {
                    toCreate.add(new Attendance(job, employees.get(entry.employeeId()), date,
                            entry.dailyWage(), entry.dayFactor(), null));
                }
            }
        }
        attendanceRepository.saveAll(toCreate);
        return new AttendanceSaveResult(toCreate.size(), skipped);
    }

    /**
     * One full day on {@code date} for each employee, at their default wage
     * (e.g. a completed daily job written to the attendance). Days already
     * recorded on this job are skipped silently.
     */
    @Transactional
    public AttendanceSaveResult saveFullDays(Long jobId, LocalDate date, Collection<Long> employeeIds) {
        List<AttendanceEntry> entries = employeeRepository.findAllById(employeeIds).stream()
                .map(employee -> new AttendanceEntry(employee.getId(), employee.getDefaultDailyWage(),
                        AttendanceMath.FULL_DAY))
                .toList();
        if (entries.isEmpty()) {
            return new AttendanceSaveResult(0, 0);
        }
        return saveBatch(jobId, List.of(date), entries);
    }

    @Transactional
    public Attendance update(Long id, BigDecimal dailyWage, BigDecimal dayFactor, String note) {
        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("error.attendance.notFound"));
        BigDecimal wage = accessControl.canViewFinancials() ? dailyWage : attendance.getDailyWage();
        validateWage(wage);
        validateFactor(dayFactor);
        attendance.setDailyWage(wage);
        attendance.setDayFactor(dayFactor);
        attendance.setNote(note == null || note.isBlank() ? null : note.trim());
        return attendance;
    }

    @Transactional
    public void delete(Long id) {
        accessControl.requireAdmin();
        attendanceRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public EmployeeAttendanceReport reportForEmployee(Long employeeId, LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<Attendance> rows = attendanceRepository.findForEmployeeBetween(employeeId, from, to);
        List<EmployeeAdvance> advances = advanceRepository.findForEmployeeBetween(employeeId, from, to);
        EmployeeAttendanceReport report = new EmployeeAttendanceReport(jobsWithAdvances(rows, advances),
                AttendanceMath.dayCount(rows), AttendanceMath.totalWage(rows),
                AttendanceMath.totalAdvance(advances), advances.stream().map(AttendanceService::toLine).toList());
        return accessControl.canViewFinancials() ? report : report.withoutWages();
    }

    @Transactional(readOnly = true)
    public AttendanceMatrix matrix(LocalDate from, LocalDate to) {
        List<LocalDate> dates = expandDates(from, to, false, false);
        List<Attendance> rows = attendanceRepository.findAllBetween(from, to);
        List<AttendanceMatrix.Row> matrixRows = AttendanceMath.groupBy(rows, Attendance::getEmployee).entrySet()
                .stream()
                .map(entry -> new AttendanceMatrix.Row(entry.getKey().getId(), entry.getKey().getName(),
                        cellsByDate(entry.getValue())))
                .toList();
        return new AttendanceMatrix(dates, matrixRows);
    }

    private Map<LocalDate, List<AttendanceMatrix.Cell>> cellsByDate(List<Attendance> rows) {
        return rows.stream().collect(Collectors.groupingBy(Attendance::getAttendanceDate,
                Collectors.mapping(a -> new AttendanceMatrix.Cell(JobLabels.shortName(a.getJob()), a.getDayFactor()),
                        Collectors.toList())));
    }

    /**
     * The jobs he worked on, each carrying what he was handed there, plus a
     * row for a job where he took money but has not yet worked a day — that
     * row is the whole point, since it is money out with nothing earned
     * against it yet. Jobs are ordered by the first thing that happened on
     * them, worked day or advance.
     */
    private List<EmployeeJobAttendance> jobsWithAdvances(List<Attendance> rows, List<EmployeeAdvance> advances) {
        Map<Job, List<Attendance>> byJob = AttendanceMath.groupBy(rows, Attendance::getJob);
        Map<Job, BigDecimal> advanceByJob = new LinkedHashMap<>();
        Map<Job, LocalDate> firstAdvance = new LinkedHashMap<>();
        for (EmployeeAdvance advance : advances) {
            advanceByJob.merge(advance.getJob(), advance.getAmount(), BigDecimal::add);
            firstAdvance.putIfAbsent(advance.getJob(), advance.getAdvanceDate());
        }
        List<Dated<EmployeeJobAttendance>> jobs = new ArrayList<>();
        for (Map.Entry<Job, List<Attendance>> entry : byJob.entrySet()) {
            Job job = entry.getKey();
            // workedDays() sorts, the repository rows need not be; take the sorted first day.
            EmployeeJobAttendance attendance = toJobAttendance(job, entry.getValue(), advanceByJob.get(job));
            jobs.add(new Dated<>(attendance.days().get(0).date(), attendance));
        }
        for (Map.Entry<Job, BigDecimal> entry : advanceByJob.entrySet()) {
            Job job = entry.getKey();
            if (!byJob.containsKey(job)) {
                jobs.add(new Dated<>(firstAdvance.get(job), toJobAttendance(job, List.of(), entry.getValue())));
            }
        }
        return jobs.stream()
                .sorted(Comparator.comparing(Dated::date, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Dated::value)
                .toList();
    }

    /** A row with the date it should sort by, so the ordering key is carried, not recomputed. */
    private record Dated<T>(LocalDate date, T value) {
    }

    private EmployeeJobAttendance toJobAttendance(Job job, List<Attendance> rows, BigDecimal advanceTotal) {
        return new EmployeeJobAttendance(job.getId(), job.getType(), JobLabels.full(job),
                AttendanceMath.dayCount(rows), AttendanceMath.totalWage(rows), advanceTotal,
                AttendanceMath.workedDays(rows));
    }

    /**
     * Every advance in a date range with the wage it is paid against, for the
     * "who has had what" tab. Nothing here is a cost: the sums are what was
     * earned and what has already changed hands.
     */
    @Transactional(readOnly = true)
    public AdvanceOverview advanceOverview(LocalDate from, LocalDate to) {
        validateRange(from, to);
        if (!accessControl.canViewFinancials()) {
            return AdvanceOverview.empty();
        }
        List<Attendance> rows = attendanceRepository.findAllBetween(from, to);
        List<EmployeeAdvance> advances = advanceRepository.findAllBetween(from, to);
        List<EmployeeWageSummary> employees = AttendanceMath.summarizeByEmployee(rows, advances).stream()
                .filter(summary -> summary.advanceTotal() != null || summary.dayCount().signum() > 0)
                .toList();
        return new AdvanceOverview(employees, advances.stream().map(AttendanceService::toLine).toList(),
                AttendanceMath.totalWage(rows), AttendanceMath.totalAdvance(advances));
    }

    private static EmployeeAdvanceLine toLine(EmployeeAdvance advance) {
        return new EmployeeAdvanceLine(advance.getId(), advance.getAdvanceDate(), advance.getJob().getId(),
                JobLabels.full(advance.getJob()), advance.getEmployee().getId(), advance.getEmployee().getName(),
                advance.getAmount(), advance.getNote());
    }

    private Map<Long, Employee> loadEmployees(List<AttendanceEntry> entries) {
        List<Long> ids = entries.stream().map(AttendanceEntry::employeeId).toList();
        Map<Long, Employee> employees = employeeRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity()));
        if (employees.size() != Set.copyOf(ids).size()) {
            throw new NotFoundException("error.employee.notFound");
        }
        return employees;
    }

    /** A MANAGER's rows always take the employee's default wage, whatever was sent. */
    private List<AttendanceEntry> withAllowedWages(List<AttendanceEntry> entries, Map<Long, Employee> employees) {
        if (accessControl.canViewFinancials()) {
            return entries;
        }
        return entries.stream()
                .map(entry -> new AttendanceEntry(entry.employeeId(),
                        employees.get(entry.employeeId()).getDefaultDailyWage(), entry.dayFactor()))
                .toList();
    }

    private void validateSelection(List<LocalDate> dates, List<AttendanceEntry> entries) {
        if (dates == null || dates.isEmpty()) {
            throw new ValidationException("error.attendance.date.required");
        }
        if (entries == null || entries.isEmpty()) {
            throw new ValidationException("error.attendance.employee.required");
        }
    }

    private void validateEntries(List<AttendanceEntry> entries) {
        for (AttendanceEntry entry : entries) {
            validateWage(entry.dailyWage());
            validateFactor(entry.dayFactor());
        }
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new ValidationException("error.attendance.date.required");
        }
        if (to.isBefore(from)) {
            throw new ValidationException("error.attendance.range.endBeforeStart");
        }
    }

    private void validateWage(BigDecimal wage) {
        if (wage == null || wage.signum() < 0) {
            throw new ValidationException("error.attendance.wage.negative");
        }
    }

    private void validateFactor(BigDecimal factor) {
        if (!AttendanceMath.isAllowedFactor(factor)) {
            throw new ValidationException("error.attendance.dayFactor.invalid");
        }
    }

    private static BigDecimal factorOf(AttendanceEntry entry) {
        return entry.dayFactor() == null ? AttendanceMath.FULL_DAY : entry.dayFactor();
    }

    private static String key(Long employeeId, LocalDate date) {
        return employeeId + "|" + date;
    }
    /** Deletes the selected attendance rows in one statement; ADMIN only. */
    @Transactional
    public BulkDeletionResult deleteAll(Collection<Long> ids) {
        accessControl.requireAdmin();
        List<Long> distinct = ids.stream().distinct().toList();
        attendanceRepository.deleteAllByIdInBatch(distinct);
        return BulkDeletionResult.allDeleted(distinct.size());
    }
}
