package com.electrician.tracker.service.employee;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.electrician.tracker.domain.employee.Employee;
import com.electrician.tracker.domain.employee.EmployeePayment;
import com.electrician.tracker.domain.employee.PaymentKind;
import com.electrician.tracker.dto.common.BulkDeletionResult;
import com.electrician.tracker.repository.employee.EmployeePaymentRepository;
import com.electrician.tracker.repository.employee.EmployeeRepository;
import com.electrician.tracker.service.common.BulkDeletions;
import com.electrician.tracker.service.exception.NotFoundException;
import com.electrician.tracker.service.exception.ValidationException;
import com.electrician.tracker.service.user.AccessControl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Money handed to a worker: advances ("avans") and wages ("ödeme").
 *
 * <p>Both belong to the man rather than to a job. He is paid for his week, and
 * that week may have been spread over three sites; nobody counting out the
 * cash decides which one it comes out of. So there is no job to pass in, and
 * no site's figures change when one is recorded.
 *
 * <p>Neither is a cost of its own. What the labour costs is what the
 * attendance sheet says was earned; this is that sum changing hands. It only
 * records who has had how much, which is what answers "what do I still owe
 * this man".
 *
 * <p>Money, therefore only for a user who may see it: a MANAGER neither reads
 * nor writes these.
 */
@Service
public class EmployeePaymentService {

    private final EmployeePaymentRepository paymentRepository;
    private final EmployeeRepository employeeRepository;
    private final AccessControl accessControl;

    public EmployeePaymentService(EmployeePaymentRepository paymentRepository,
            EmployeeRepository employeeRepository, AccessControl accessControl) {
        this.paymentRepository = paymentRepository;
        this.employeeRepository = employeeRepository;
        this.accessControl = accessControl;
    }

    @Transactional(readOnly = true)
    public List<EmployeePayment> findForEmployeeBetween(Long employeeId, LocalDate from, LocalDate to) {
        if (!accessControl.canViewFinancials()) {
            return List.of();
        }
        return paymentRepository.findForEmployeeBetween(employeeId, from, to);
    }

    @Transactional(readOnly = true)
    public List<EmployeePayment> findAllBetween(LocalDate from, LocalDate to) {
        if (!accessControl.canViewFinancials()) {
            return List.of();
        }
        return paymentRepository.findAllBetween(from, to);
    }

    @Transactional
    public EmployeePayment create(Long employeeId, LocalDate date, BigDecimal amount, PaymentKind kind,
            String note) {
        requireFinancials();
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new NotFoundException("error.employee.notFound"));
        return paymentRepository.save(new EmployeePayment(employee, validDate(date), validAmount(amount),
                validKind(kind), blankToNull(note)));
    }

    @Transactional
    public EmployeePayment update(Long id, LocalDate date, BigDecimal amount, PaymentKind kind, String note) {
        requireFinancials();
        EmployeePayment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("error.employeePayment.notFound"));
        payment.setPaymentDate(validDate(date));
        payment.setAmount(validAmount(amount));
        payment.setKind(validKind(kind));
        payment.setNote(blankToNull(note));
        return paymentRepository.save(payment);
    }

    @Transactional
    public void delete(Long id) {
        accessControl.requireAdmin();
        if (!paymentRepository.existsById(id)) {
            throw new NotFoundException("error.employeePayment.notFound");
        }
        paymentRepository.deleteById(id);
    }

    @Transactional
    public BulkDeletionResult deleteAll(List<Long> ids) {
        accessControl.requireAdmin();
        // Nothing hangs off a payment, so none is ever held back.
        return BulkDeletions.deleteUnreferenced(ids, Map.of(), paymentRepository::deleteAllByIdInBatch);
    }

    /** Wages and what is paid against them are money; a MANAGER touches neither. */
    private void requireFinancials() {
        if (!accessControl.canViewFinancials()) {
            accessControl.requireAdmin();
        }
    }

    /** A payment of nothing is not a record, it is a mistake. */
    private static BigDecimal validAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("error.employeePayment.amountRequired");
        }
        return amount;
    }

    private static LocalDate validDate(LocalDate date) {
        if (date == null) {
            throw new ValidationException("error.employeePayment.dateRequired");
        }
        return date;
    }

    private static PaymentKind validKind(PaymentKind kind) {
        if (kind == null) {
            throw new ValidationException("error.employeePayment.kindRequired");
        }
        return kind;
    }

    private static String blankToNull(String note) {
        return note == null || note.isBlank() ? null : note.trim();
    }
}
