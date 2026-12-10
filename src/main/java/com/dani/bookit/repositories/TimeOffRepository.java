package com.dani.bookit.repositories;

import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.TimeOff;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface TimeOffRepository extends JpaRepository<TimeOff, Long> {

    List<TimeOff> findByEmployee(Employee employee);

    List<TimeOff> findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(
            Employee employee, LocalDateTime end, LocalDateTime start);

    /**
     * Bloqueos de un empleado que solapan el rango [start, end), ordenados.
     * Aprovecha idx_time_off_employee_range (employee_id, start_datetime,
     * end_datetime).
     */
    List<TimeOff> findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
            Employee employee, LocalDateTime end, LocalDateTime start);

    /**
     * Bloqueos de todos los empleados de un negocio que solapan el rango
     * [start, end), ordenados por inicio.
     */
    List<TimeOff> findByEmployee_BusinessAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
            Business business, LocalDateTime end, LocalDateTime start);

}
