package com.electrician.tracker.repository.employee;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import com.electrician.tracker.domain.employee.EmployeeAdvance;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeAdvanceRepository extends JpaRepository<EmployeeAdvance, Long> {

    /** Every advance, for the board; fetched with its job and employee so the list costs one query. */
    @Override
    @EntityGraph(attributePaths = { "job", "employee" })
    List<EmployeeAdvance> findAll();

    @EntityGraph(attributePaths = "employee")
    List<EmployeeAdvance> findByJobIdOrderByAdvanceDateAsc(Long jobId);

    @Query("select a from EmployeeAdvance a "
            + "join fetch a.employee "
            + "join fetch a.job j "
            + "join fetch j.customer "
            + "where a.employee.id = :employeeId and a.advanceDate between :from and :to "
            + "order by a.advanceDate")
    List<EmployeeAdvance> findForEmployeeBetween(@Param("employeeId") Long employeeId,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Every advance in a date range, for the "who got what" screen; one query. */
    @Query("select a from EmployeeAdvance a "
            + "join fetch a.employee "
            + "join fetch a.job j "
            + "join fetch j.customer "
            + "where a.advanceDate between :from and :to "
            + "order by a.advanceDate, a.id")
    List<EmployeeAdvance> findAllBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    long countByEmployeeId(Long employeeId);

    long countByJobIdIn(Collection<Long> jobIds);
}
