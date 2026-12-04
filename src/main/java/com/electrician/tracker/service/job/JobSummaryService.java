package com.electrician.tracker.service.job;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.electrician.tracker.domain.employee.Attendance;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.domain.job.JobType;
import com.electrician.tracker.domain.job.Payment;
import com.electrician.tracker.domain.material.MaterialItem;
import com.electrician.tracker.dto.common.VatBreakdown;
import com.electrician.tracker.dto.job.DashboardFigures;
import com.electrician.tracker.dto.job.JobBoard;
import com.electrician.tracker.dto.job.JobDetail;
import com.electrician.tracker.dto.job.JobSummary;
import com.electrician.tracker.dto.job.RecentActivity;
import com.electrician.tracker.repository.employee.AttendanceRepository;
import com.electrician.tracker.repository.employee.EmployeeAdvanceRepository;
import com.electrician.tracker.repository.job.JobRepository;
import com.electrician.tracker.repository.job.PaymentRepository;
import com.electrician.tracker.repository.material.MaterialItemRepository;
import com.electrician.tracker.service.exception.NotFoundException;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.service.user.FinancialDataMasker;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Job figures ("IsOzeti") for the screens. Everything returned passes through
 * {@link FinancialDataMasker}, so a MANAGER never receives cost, profit,
 * receivable, payment, purchase or wage figures. The dashboard and every
 * site are ADMIN only; a MANAGER only loads services.
 */
@Service
public class JobSummaryService {

    private static final Set<RecentActivity.Kind> NON_FINANCIAL_ACTIVITIES =
            EnumSet.of(RecentActivity.Kind.JOB_OPENED, RecentActivity.Kind.MATERIAL);

    private final JobRepository jobRepository;
    private final MaterialItemRepository materialItemRepository;
    private final AttendanceRepository attendanceRepository;
    private final EmployeeAdvanceRepository employeeAdvanceRepository;
    private final PaymentRepository paymentRepository;
    private final FinancialDataMasker masker;
    private final AccessControl accessControl;
    private final JobSummaryCalculator calculator = new JobSummaryCalculator();
    private final DashboardCalculator dashboardCalculator = new DashboardCalculator();

    public JobSummaryService(JobRepository jobRepository, MaterialItemRepository materialItemRepository,
            AttendanceRepository attendanceRepository, EmployeeAdvanceRepository employeeAdvanceRepository,
            PaymentRepository paymentRepository,
            FinancialDataMasker masker, AccessControl accessControl) {
        this.jobRepository = jobRepository;
        this.materialItemRepository = materialItemRepository;
        this.attendanceRepository = attendanceRepository;
        this.employeeAdvanceRepository = employeeAdvanceRepository;
        this.paymentRepository = paymentRepository;
        this.masker = masker;
        this.accessControl = accessControl;
    }

    @Transactional(readOnly = true)
    public JobSummary summarize(Long jobId) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("error.job.notFound"));
        accessControl.requireAccess(job.getType());

        return masker.mask(calculator.calculate(
                job,
                materialItemRepository.findByJobIdOrderByItemDateAsc(jobId),
                attendanceRepository.findByJobIdOrderByAttendanceDateAsc(jobId),
                paymentRepository.findByJobIdOrderByPaymentDateAsc(jobId),
                employeeAdvanceRepository.findByJobIdOrderByAdvanceDateAsc(jobId)));
    }

    /**
     * What the customer still owes on a job (zero when fully paid or
     * overpaid); empty for a user who may not see receivables.
     */
    @Transactional(readOnly = true)
    public Optional<BigDecimal> outstandingBalance(Long jobId) {
        BigDecimal remaining = summarize(jobId).remaining();
        if (remaining == null) {
            return Optional.empty();
        }
        return Optional.of(remaining.signum() < 0 ? BigDecimal.ZERO : remaining);
    }

    /**
     * What each customer still owes across every job of theirs, keyed by
     * customer id; empty for a user who may not see receivables.
     *
     * <p>Built from the same aggregated board the main screen uses, so the
     * customer list costs a fixed handful of queries however many customers
     * exist. A job that was overpaid is left out rather than offsetting
     * another job: money paid twice on one job is not credit against a
     * different debt.
     */
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> outstandingByCustomer() {
        if (masker.isMasking()) {
            return Map.of();
        }
        JobBoard board = loadFullBoard(job -> true);
        Map<Long, BigDecimal> byCustomer = new HashMap<>();
        for (Job job : board.jobs()) {
            JobSummary summary = board.summaries().get(job.getId());
            BigDecimal remaining = summary == null ? null : summary.remaining();
            if (remaining != null && remaining.signum() > 0) {
                byCustomer.merge(job.getCustomer().getId(), remaining, BigDecimal::add);
            }
        }
        return byCustomer;
    }

    /** Reloads a single job (4 queries) so only its panel needs refreshing. */
    @Transactional(readOnly = true)
    public JobDetail loadJobDetail(Long jobId) {
        Job job = jobRepository.findWithCustomerById(jobId)
                .orElseThrow(() -> new NotFoundException("error.job.notFound"));
        accessControl.requireAccess(job.getType());
        List<MaterialItem> materials = materialItemRepository.findByJobIdOrderByItemDateAsc(jobId);
        List<Attendance> attendances = attendanceRepository.findByJobIdOrderByAttendanceDateAsc(jobId);
        List<EmployeeAdvance> advances = employeeAdvanceRepository.findByJobIdOrderByAdvanceDateAsc(jobId);
        List<Payment> payments = paymentRepository.findByJobIdOrderByPaymentDateAsc(jobId);
        return masker.mask(new JobDetail(job,
                calculator.calculate(job, materials, attendances, payments, advances),
                materials, attendances, advances, payments));
    }

    /**
     * VAT split of a job that is still being filled in (not saved yet), for
     * live totals in the service form.
     */
    public VatBreakdown previewSale(Job draftJob, List<MaterialItem> draftMaterials) {
        return calculator.saleBreakdown(draftJob, draftMaterials);
    }

    /**
     * Loads every job (sites and services) together with its summary in a
     * fixed number of queries (one per table), regardless of how many jobs
     * exist, so no screen ever queries per job. ADMIN only.
     */
    @Transactional(readOnly = true)
    public JobBoard loadBoard() {
        accessControl.requireAdmin();
        return masker.mask(loadFullBoard(job -> true));
    }

    /** Like {@link #loadBoard()} but services only, for both roles. */
    @Transactional(readOnly = true)
    public JobBoard loadServiceBoard() {
        return masker.mask(loadFullBoard(job -> job.getType() == JobType.SERVICE));
    }

    /** Main-screen cards and latest activities (ADMIN only). */
    @Transactional(readOnly = true)
    public DashboardFigures loadDashboard(YearMonth month) {
        accessControl.requireAdmin();
        Set<RecentActivity.Kind> kinds = masker.isMasking()
                ? NON_FINANCIAL_ACTIVITIES : EnumSet.allOf(RecentActivity.Kind.class);
        return masker.mask(dashboardCalculator.calculate(loadFullBoard(job -> true), month, kinds));
    }

    /** "Bekleyen servis ödemesi" of an already-loaded board; {@code null} when it was masked. */
    public BigDecimal pendingServicePayment(JobBoard board) {
        return masker.isMasking() ? null : dashboardCalculator.pendingServicePayment(board);
    }

    private JobBoard loadFullBoard(Predicate<Job> included) {
        List<Job> jobs = jobRepository.findAll().stream().filter(included).toList();
        Set<Long> jobIds = jobs.stream().map(Job::getId).collect(Collectors.toSet());
        Map<Long, List<MaterialItem>> materialsByJob = groupByJobId(materialItemRepository.findAll(),
                item -> item.getJob().getId(), jobIds);
        Map<Long, List<Attendance>> attendancesByJob = groupByJobId(attendanceRepository.findAll(),
                attendance -> attendance.getJob().getId(), jobIds);
        Map<Long, List<EmployeeAdvance>> advancesByJob = groupByJobId(employeeAdvanceRepository.findAll(),
                advance -> advance.getJob().getId(), jobIds);
        Map<Long, List<Payment>> paymentsByJob = groupByJobId(paymentRepository.findAll(),
                payment -> payment.getJob().getId(), jobIds);

        Map<Long, JobSummary> summaries = jobs.stream().collect(Collectors.toMap(
                Job::getId,
                job -> calculator.calculate(
                        job,
                        materialsByJob.getOrDefault(job.getId(), List.of()),
                        attendancesByJob.getOrDefault(job.getId(), List.of()),
                        paymentsByJob.getOrDefault(job.getId(), List.of()),
                        advancesByJob.getOrDefault(job.getId(), List.of()))));

        return new JobBoard(jobs, summaries, materialsByJob, attendancesByJob, advancesByJob, paymentsByJob);
    }

    private <T> Map<Long, List<T>> groupByJobId(List<T> items, Function<T, Long> jobIdExtractor, Set<Long> jobIds) {
        return items.stream()
                .filter(item -> jobIds.contains(jobIdExtractor.apply(item)))
                .collect(Collectors.groupingBy(jobIdExtractor));
    }
}
