package com.electrician.tracker.service.employee;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.dto.common.BulkDeletionResult;
import com.electrician.tracker.dto.common.IdCount;
import com.electrician.tracker.dto.employee.EmployeeAccount;
import com.electrician.tracker.dto.employee.EmployeeWageSummary;
import com.electrician.tracker.repository.employee.AttendanceRepository;
import com.electrician.tracker.repository.employee.EmployeePaymentRepository;
import com.electrician.tracker.repository.employee.EmployeeRepository;
import com.electrician.tracker.service.common.BulkDeletions;
import com.electrician.tracker.service.exception.NotFoundException;
import com.electrician.tracker.service.exception.ReferencedEntityException;
import com.electrician.tracker.service.exception.ValidationException;
import com.electrician.tracker.service.user.AccessControl;
import com.electrician.tracker.service.user.FinancialDataMasker;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Employees. A MANAGER never sees or sets wages: employees they add start
 * with a zero wage (the ADMIN fills it in), their edits keep the stored wage.
 * Only an ADMIN deletes employees.
 */
@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final AttendanceRepository attendanceRepository;
    private final EmployeePaymentRepository paymentRepository;
    private final AccessControl accessControl;
    private final FinancialDataMasker masker;

    public EmployeeService(EmployeeRepository employeeRepository, AttendanceRepository attendanceRepository,
            EmployeePaymentRepository paymentRepository, AccessControl accessControl, FinancialDataMasker masker) {
        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
        this.paymentRepository = paymentRepository;
        this.accessControl = accessControl;
        this.masker = masker;
    }

    /**
     * Every employee with what he has worked, taken and is still owed, all
     * time. Two queries whatever the number of people: the rows are totalled
     * in memory rather than per employee, so the screen does not fan out.
     */
    @Transactional(readOnly = true)
    public List<EmployeeAccount> loadAccounts() {
        boolean money = accessControl.canViewFinancials();
        Map<Long, EmployeeWageSummary> totals = new LinkedHashMap<>();
        for (EmployeeWageSummary summary : AttendanceMath.summarizeByEmployee(attendanceRepository.findAll(),
                money ? paymentRepository.findAll() : List.of())) {
            totals.put(summary.employeeId(), summary);
        }
        return findAll().stream().map(employee -> toAccount(employee, totals.get(employee.getId()), money)).toList();
    }

    private static EmployeeAccount toAccount(Employee employee, EmployeeWageSummary totals, boolean money) {
        BigDecimal days = totals == null ? BigDecimal.ZERO : totals.dayCount();
        if (!money) {
            return new EmployeeAccount(employee, days, null, null, null);
        }
        return new EmployeeAccount(employee, days,
                totals == null ? BigDecimal.ZERO : totals.totalWage(),
                totals == null ? null : totals.advanceTotal(),
                totals == null ? null : totals.wagePaidTotal());
    }

    @Transactional(readOnly = true)
    public List<Employee> findAll() {
        return masker.maskEmployees(employeeRepository.findAll());
    }

    @Transactional(readOnly = true)
    public List<Employee> findAllActive() {
        return masker.maskEmployees(employeeRepository.findByActiveTrue());
    }

    @Transactional(readOnly = true)
    public Employee findById(Long id) {
        return masker.maskEmployee(findEntity(id));
    }

    @Transactional
    public Employee create(Employee employee) {
        if (!accessControl.canViewFinancials()) {
            employee.setDefaultDailyWage(BigDecimal.ZERO);
        }
        validate(employee);
        return employeeRepository.save(employee);
    }

    @Transactional
    public Employee update(Long id, Employee changes) {
        Employee existing = findEntity(id);
        if (!accessControl.canViewFinancials()) {
            changes.setDefaultDailyWage(existing.getDefaultDailyWage());
        }
        validate(changes);
        existing.setName(changes.getName());
        existing.setDefaultDailyWage(changes.getDefaultDailyWage());
        existing.setMaster(changes.isMaster());
        existing.setActive(changes.isActive());
        return existing;
    }

    @Transactional
    public void setActive(Long id, boolean active) {
        findEntity(id).setActive(active);
    }

    @Transactional
    public void delete(Long id) {
        accessControl.requireAdmin();
        long attendanceCount = attendanceRepository.countByEmployeeId(id);
        if (attendanceCount > 0) {
            throw new ReferencedEntityException("error.employee.delete.hasAttendance", attendanceCount);
        }
        employeeRepository.deleteById(id);
    }

    private Employee findEntity(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("error.employee.notFound"));
    }

    private void validate(Employee employee) {
        if (employee.getName() == null || employee.getName().isBlank()) {
            throw new ValidationException("error.employee.name.required");
        }
        if (employee.getDefaultDailyWage() == null || employee.getDefaultDailyWage().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("error.employee.wage.negative");
        }
    }
    /** Deletes the selected employees without attendance; the others are skipped (they can be made inactive). */
    @Transactional
    public BulkDeletionResult deleteAll(Collection<Long> ids) {
        accessControl.requireAdmin();
        Map<String, List<IdCount>> references = new LinkedHashMap<>();
        references.put("error.employee.delete.hasAttendance", attendanceRepository.countByEmployeeIds(ids));
        return BulkDeletions.deleteUnreferenced(ids, references, employeeRepository::deleteAllByIdInBatch);
    }

    /** "Seçilenleri pasife al" for employees. */
    @Transactional
    public void deactivateAll(Collection<Long> ids) {
        accessControl.requireAdmin();
        employeeRepository.findAllById(ids).forEach(employee -> employee.setActive(false));
    }
}
