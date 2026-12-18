package com.dani.bookit.repositories;

import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * Citas no canceladas de un empleado cuyo intervalo [inicio, inicio+duracion)
     * solapa [start, end). La duracion vive en services, asi que el solape se
     * calcula en PostgreSQL con aritmetica de intervalos. Usa el indice V4 por
     * employee_id + appointment_datetime. Se usa para avisar de conflictos al
     * crear un bloqueo, nunca para cancelar citas.
     */
    @Query(value = """
            select a.* from appointments a
            left join services s on s.id = a.service_id
            where a.employee_id = :employeeId
              and a.status <> 'CANCELLED'
              and a.appointment_datetime < :end
              and a.appointment_datetime
                  + (coalesce(a.service_duration_minutes, s.duration, 0) * interval '1 minute') > :start
            order by a.appointment_datetime asc
            """, nativeQuery = true)
    List<Appointment> findActiveOverlappingRange(@Param("employeeId") Long employeeId,
                                                 @Param("start") LocalDateTime start,
                                                 @Param("end") LocalDateTime end);

}
