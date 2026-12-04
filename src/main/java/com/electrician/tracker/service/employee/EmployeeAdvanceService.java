package com.electrician.tracker.service.employee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeeAdvance;
import com.electrician.tracker.domain.job.Job;
import com.electrician.tracker.dto.common.BulkDeletionResult;
import com.electrician.tracker.repository.employee.EmployeeAdvanceRepository;
import com.electrician.tracker.repository.employee.EmployeeRepository;
import com.electrician.tracker.repository.job.JobRepository;
import com.electrician.tracker.service.common.BulkDeletions;
import com.electrician.tracker.service.exception.NotFoundException;
import com.electrician.tracker.service.exception.ValidationException;
import com.electrician.tracker.service.user.AccessControl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Advances ("avans"): money handed to a worker against the days he has worked
 * on a site, before payday.
 *
 * <p>An advance is never a cost of its own. What the labour costs the site is
 * what the attendance sheet says was earned; paying part of it early does not
 * make the site pay twice. So nothing here touches a job's profit — it only
 * records who has had how much, which is what answers "what do I still owe
 * this man".
 *
 * <p>Money, therefore only for a user who may see it: a MANAGER neither reads
 * nor writes advances.
 */
@Service
public class EmployeeAdvanceService {

    private final EmployeeAdvanceRepository advanceRepository;
    private final JobRepository jobRepository;
    private final EmployeeRepository employeeRepository;
    private final AccessControl accessControl;

    public EmployeeAdvanceService(EmployeeAdvanceRepository advanceRepository, JobRepository jobRepository,
            EmployeeRepository employeeRepository, AccessControl accessControl) {
        this.advanceRepository = advanceRepository;
        this.jobRepository = jobRepository;
        this.employeeRepository = employeeRepository;
        this.accessControl = accessControl;
    }

    @Transactional(readOnly = true)
    public List<EmployeeAdvance> findForJob(Long jobId) {
        if (!accessControl.canViewFinancials()) {
            return List.of();
        }
        return advanceRepository.findByJobIdOrderByAdvanceDateAsc(jobId);
    }

    @Transactional(readOnly = true)
    public List<EmployeeAdvance> findForEmployeeBetween(Long employeeId, LocalDate from, LocalDate to) {
        if (!accessControl.canViewFinancials()) {
            return List.of();
        }
        return advanceRepository.findForEmployeeBetween(employeeId, from, to);
    }

    @Transactional
    public EmployeeAdvance create(Long jobId, Long employeeId, LocalDate date, BigDecimal amount, String note) {
        requireFinancials();
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new NotFoundException("error.job.notFound"));
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("error.employee.notFound"));
        return advanceRepository.save(new EmployeeAdvance(job, employee, validDate(date), validAmount(amount),
                blankToNull(note)));
    }

    @Transactional
    public EmployeeAdvance update(Long id, LocalDate date, BigDecimal amount, String note) {
        requireFinancials();
        EmployeeAdvance advance = advanceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("error.advance.notFound"));
        advance.setAdvanceDate(validDate(date));
        advance.setAmount(validAmount(amount));
        advance.setNote(blankToNull(note));
        return advanceRepository.save(advance);
    }

    @Transactional
    public void delete(Long id) {
        accessControl.requireAdmin();
        if (!advanceRepository.existsById(id)) {
            throw new NotFoundException("error.advance.notFound");
        }
        advanceRepository.deleteById(id);
    }

    @Transactional
    public BulkDeletionResult deleteAll(List<Long> ids) {
        accessControl.requireAdmin();
        // Nothing hangs off an advance, so none is ever held back.
        return BulkDeletions.deleteUnreferenced(ids, Map.of(), advanceRepository::deleteAllByIdInBatch);
    }

    /** Wages and what is paid against them are money; a MANAGER touches neither. */
    private void requireFinancials() {
        if (!accessControl.canViewFinancials()) {
            accessControl.requireAdmin();
        }
    }

    /** An advance of nothing is not a record, it is a mistake. */
    private static BigDecimal validAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("error.advance.amountRequired");
        }
        return amount;
    }

    private static LocalDate validDate(LocalDate date) {
        if (date == null) {
            throw new ValidationException("error.advance.dateRequired");
        }
        return date;
    }

    private static String blankToNull(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }
}
