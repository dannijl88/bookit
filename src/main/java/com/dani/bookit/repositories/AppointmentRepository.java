package com.dani.bookit.repositories;

import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByClient(User client);
    List<Appointment> findByEmployeeAndAppointmentDatetimeBetween(Employee employee, LocalDateTime start, LocalDateTime end);
    Page<Appointment> findByClient(User client, Pageable pageable);
    Page<Appointment> findByEmployee_Business(Business business, Pageable pageable);

    /**
     * Citas de un empleado en un rango semiabierto [start, end), ordenadas.
     * Aprovecha el indice V4 (employee_id, appointment_datetime).
     */
    List<Appointment> findByEmployeeAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
            Employee employee, LocalDateTime start, LocalDateTime end);

    /**
     * Citas de todos los empleados de un negocio en [start, end), ordenadas.
     * El join usa employee_id y luego el indice V4 para la parte de fecha.
     */
    List<Appointment> findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
            Business business, LocalDateTime start, LocalDateTime end);

}
