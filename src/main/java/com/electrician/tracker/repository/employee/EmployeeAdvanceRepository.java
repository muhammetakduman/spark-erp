package com.electrician.tracker.repository.employee;

import java.time.LocalDate;
import java.util.List;

import com.electrician.tracker.domain.employee.EmployeeAdvance;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeAdvanceRepository extends JpaRepository<EmployeeAdvance, Long> {

    @Override
    @EntityGraph(attributePaths = "employee")
    List<EmployeeAdvance> findAll();

    @Query("select a from EmployeeAdvance a "
            + "join fetch a.employee "
            + "where a.employee.id = :employeeId and a.advanceDate between :from and :to "
            + "order by a.advanceDate, a.id")
    List<EmployeeAdvance> findForEmployeeBetween(@Param("employeeId") Long employeeId,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Every advance in a date range, for the "who got what" screen; one query. */
    @Query("select a from EmployeeAdvance a "
            + "join fetch a.employee "
            + "where a.advanceDate between :from and :to "
            + "order by a.advanceDate, a.id")
    List<EmployeeAdvance> findAllBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    long countByEmployeeId(Long employeeId);
}
