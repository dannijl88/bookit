package com.dani.bookit.services;

import com.dani.bookit.dto.AgendaResponseDto;
import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.dto.TimeOffResponseDto;
import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.Status;
import com.dani.bookit.entities.TimeOff;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidAppointmentDateTimeException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.mappers.AppointmentMapper;
import com.dani.bookit.mappers.TimeOffMapper;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Agenda diaria/semanal del propietario: citas y bloqueos de los empleados del
 * negocio en un rango de dias, ordenados por hora de inicio.
 *
 * El rango maximo es de 14 dias naturales (ambos extremos incluidos). Las
 * consultas son semiabiertas [start, end) para que no se solapen dos dias.
 */
@Service
@RequiredArgsConstructor
public class AgendaService {

    static final int MAX_RANGE_DAYS = 14;

    private final BusinessRepository businessRepository;
    private final EmployeeRepository employeeRepository;
    private final AppointmentRepository appointmentRepository;
    private final TimeOffRepository timeOffRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AgendaResponseDto getAgenda(Long businessId, LocalDate from, LocalDate to,
                                       Long employeeId, boolean includeCancelled, Long userId) {

        LocalDate today = LocalDate.now(clock);
        LocalDate rangeFrom = from != null ? from : today;
        LocalDate rangeTo = to != null ? to : rangeFrom;

        if (rangeTo.isBefore(rangeFrom)) {
            throw new InvalidAppointmentDateTimeException("INVALID_AGENDA_RANGE",
                    "Agenda 'to' date must be on or after 'from' date");
        }
        if (ChronoUnit.DAYS.between(rangeFrom, rangeTo) > MAX_RANGE_DAYS - 1) {
            throw new InvalidAppointmentDateTimeException("AGENDA_RANGE_TOO_LONG",
                    "Agenda range cannot exceed " + MAX_RANGE_DAYS + " days");
        }

        Business business = businessRepository.findById(businessId).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + businessId));
        if (!business.getOwner().getId().equals(userId)) {
            throw new AccessDeniedCustomException("You don't have permission");
        }

        LocalDateTime rangeStart = rangeFrom.atStartOfDay();
        LocalDateTime rangeEnd = rangeTo.plusDays(1).atStartOfDay();

        List<Appointment> appointments;
        List<TimeOff> timeOffs;
        if (employeeId != null) {
            Employee employee = employeeRepository.findById(employeeId).orElseThrow(() ->
                    new ResourceNotFoundException("Employee not found with id: " + employeeId));
            if (!employee.getBusiness().getId().equals(businessId)) {
                throw new ResourceNotFoundException("Employee not found with id: " + employeeId);
            }
            appointments = appointmentRepository
                    .findByEmployeeAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                            employee, rangeStart, rangeEnd);
            timeOffs = timeOffRepository
                    .findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                            employee, rangeEnd, rangeStart);
        } else {
            appointments = appointmentRepository
                    .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                            business, rangeStart, rangeEnd);
            timeOffs = timeOffRepository
                    .findByEmployee_BusinessAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                            business, rangeEnd, rangeStart);
        }

        List<AppointmentResponseDto> appointmentDtos = appointments.stream()
                .filter(appointment -> includeCancelled || appointment.getStatus() != Status.CANCELLED)
                .map(AppointmentMapper::toOwnerDto)
                .toList();
        List<TimeOffResponseDto> timeOffDtos = timeOffs.stream()
                .map(TimeOffMapper::toResponseDto)
                .toList();

        return new AgendaResponseDto(rangeFrom, rangeTo, appointmentDtos, timeOffDtos);
    }

}
