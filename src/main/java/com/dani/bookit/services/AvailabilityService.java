package com.dani.bookit.services;

import com.dani.bookit.entities.*;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AvailabilityService {

    static final int DEFAULT_STEP_MINUTES = 15;
    static final int DEFAULT_MARGIN_MINUTES = 0;

    private final EmployeeRepository employeeRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final EmployeeScheduleRepository scheduleRepository;
    private final AppointmentRepository appointmentRepository;
    private final TimeOffRepository timeOffRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<LocalTime> getAvailableSlots(Long employeeId, Long serviceOfferingId, LocalDate date){

        LocalDate today = LocalDate.now(clock);
        if(date.isBefore(today)){
            throw new ResourceNotFoundException("AVAILABILITY_PAST_DATE",
                    "Cannot check availability for a past date: " + date);
        }

        Employee employee = employeeRepository.findById(employeeId).orElseThrow(() ->
                new ResourceNotFoundException("EMPLOYEE_NOT_FOUND", "Employee not found with id: " + employeeId));
        ServiceOffering serviceOffering = serviceOfferingRepository.findById(serviceOfferingId).orElseThrow(() ->
                new ResourceNotFoundException("SERVICE_NOT_FOUND", "Service offering not found with id: " + serviceOfferingId));

        if(!Boolean.TRUE.equals(employee.getActive())){
            throw new ResourceNotFoundException("EMPLOYEE_INACTIVE", "Employee is not active with id: " + employeeId);
        }
        if(!Boolean.TRUE.equals(serviceOffering.getActive())){
            throw new ResourceNotFoundException("SERVICE_INACTIVE", "Service offering is not active with id: " + serviceOfferingId);
        }
        if(!Boolean.TRUE.equals(employee.getBusiness().getActive())){
            throw new ResourceNotFoundException("BUSINESS_INACTIVE", "Business is not active with id: " + employee.getBusiness().getId());
        }

        if(!serviceOffering.getBusiness().getId().equals(employee.getBusiness().getId())){
            throw new ResourceNotFoundException("SERVICE_BUSINESS_MISMATCH",
                    "The service does not belong to the same business as the employee");
        }
        if(!serviceOfferingRepository.existsServiceEmployee(
                serviceOffering.getId(), employee.getId())){
            throw new ResourceNotFoundException("SERVICE_NOT_OFFERED_BY_EMPLOYEE",
                    "The employee does not offer the requested service");
        }

        List<EmployeeSchedule> schedules = scheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())
                .stream()
                .sorted((left, right) -> left.getStartTime().compareTo(right.getStartTime()))
                .toList();
        LocalDateTime startOfDay = date.atStartOfDay();
        LocalDateTime endOfDay = date.atTime(LocalTime.MAX);
        List<Appointment> dayAppointments = appointmentRepository
                .findByEmployeeAndAppointmentDatetimeBetween(employee, startOfDay, endOfDay)
                .stream()
                .filter(appointment -> appointment.getStatus() != Status.CANCELLED)
                .toList();
        List<TimeOff> timeOffs = timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(employee, endOfDay, startOfDay);
        List<LocalTime> availableHours = new ArrayList<>();
        int durationMinutes = serviceOffering.getDuration();
        Business business = employee.getBusiness();
        int stepMinutes = business.getSlotStepMinutes() != null
                ? business.getSlotStepMinutes()
                : DEFAULT_STEP_MINUTES;
        int marginMinutes = business.getAppointmentMarginMinutes() != null
                ? business.getAppointmentMarginMinutes()
                : DEFAULT_MARGIN_MINUTES;
        if (stepMinutes <= 0) {
            stepMinutes = DEFAULT_STEP_MINUTES;
        }
        LocalDateTime now = LocalDateTime.now(clock);

        for (EmployeeSchedule schedule : schedules) {
            LocalDateTime scheduleStart = date.atTime(schedule.getStartTime());
            LocalDateTime scheduleEnd = date.atTime(schedule.getEndTime());
            LocalDateTime slotStart = scheduleStart;

            // El hueco debe caber completo dentro del turno: nunca se ofrece una
            // hora cuya cita termine después del cierre del turno.
            while (!slotStart.plusMinutes(durationMinutes).isAfter(scheduleEnd)) {
                LocalDateTime slotEnd = slotStart.plusMinutes(durationMinutes);

                // Hoy solo se ofrecen horas de inicio estrictamente futuras.
                if (!date.equals(today) || slotStart.isAfter(now)) {
                    LocalDateTime finalSlotStart = slotStart;
                    LocalDateTime finalSlotEnd = slotEnd;
                    boolean overlaps = dayAppointments.stream().anyMatch(appointment -> {
                        LocalDateTime appointmentStart = appointment.getAppointmentDatetime();
                        LocalDateTime appointmentEnd = appointmentStart
                                .plusMinutes(effectiveDuration(appointment));
                        // El margen es tiempo extra después de cada cita: tanto
                        // la cita existente como la candidata lo ocupan.
                        LocalDateTime bookedUntil = appointmentEnd.plusMinutes(marginMinutes);
                        LocalDateTime candidateUntil = finalSlotEnd.plusMinutes(marginMinutes);
                        return finalSlotStart.isBefore(bookedUntil)
                                && appointmentStart.isBefore(candidateUntil);
                    });

                    boolean blocked = timeOffs.stream().anyMatch(timeOff ->
                            finalSlotStart.isBefore(timeOff.getEndDatetime())
                                    && timeOff.getStartDatetime().isBefore(finalSlotEnd));

                    if (!overlaps && !blocked) {
                        availableHours.add(slotStart.toLocalTime());
                    }
                }

                slotStart = slotStart.plusMinutes(stepMinutes);
            }
        }
        return availableHours.stream().distinct().sorted().toList();
    }

    /**
     * Duracion real de una cita ya reservada: usa la instantanea guardada al
     * reservar (o la duracion viva del servicio en citas antiguas sin ella).
     */
    private int effectiveDuration(Appointment appointment) {
        Integer snapshot = appointment.getServiceDurationMinutes();
        return snapshot != null ? snapshot : appointment.getServiceOffering().getDuration();
    }

}
