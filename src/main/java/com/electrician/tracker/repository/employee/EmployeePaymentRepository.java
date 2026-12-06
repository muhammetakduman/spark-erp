package com.electrician.tracker.repository.employee;

import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.employee.EmployeePayment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeePaymentRepository extends JpaRepository<EmployeePayment, Long> {

    @Override
    @EntityGraph(attributePaths = "employee")
    List<EmployeePayment> findAll();

    @Query("select p from EmployeePayment p "
            + "join fetch p.employee "
            + "where p.employee.id = :employeeId and p.paymentDate between :from and :to "
            + "order by p.paymentDate, p.id")
    List<EmployeePayment> findForEmployeeBetween(@Param("employeeId") Long employeeId,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Every payment in a date range, for the "who got what" screen; one query. */
    @Query("select p from EmployeePayment p "
            + "join fetch p.employee "
            + "where p.paymentDate between :from and :to "
            + "order by p.paymentDate, p.id")
    List<EmployeePayment> findAllBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    long countByEmployeeId(Long employeeId);
}
