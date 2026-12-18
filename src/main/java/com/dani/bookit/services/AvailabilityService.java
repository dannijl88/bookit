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

    private final EmployeeRepository employeeRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final EmployeeScheduleRepository scheduleRepository;
    private final AppointmentRepository appointmentRepository;
    private final TimeOffRepository timeOffRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<LocalTime> getAvailableSlots(Long employeeId, Long serviceOfferingId, LocalDate date){

        if(date.isBefore(LocalDate.now(clock))){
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

        List<EmployeeSchedule> schedules = scheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek());
        LocalDateTime startOfDay = date.atStartOfDay();
        LocalDateTime endOfDay = date.atTime(LocalTime.MAX);
        List<Appointment> newHours = appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(employee, startOfDay, endOfDay);
        List<TimeOff> timeOffs = timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(employee, endOfDay, startOfDay);
        List<LocalTime> availableHours = new ArrayList<>();
        int durationMinutes = serviceOffering.getDuration();
        Integer businessStep = serviceOffering.getBusiness().getSlotStepMinutes();
        int stepMinutes = businessStep != null ? businessStep : durationMinutes;
        for (EmployeeSchedule schedule : schedules) {
            LocalTime slotStart = schedule.getStartTime();

            while (!slotStart.plusMinutes(durationMinutes).isAfter(schedule.getEndTime())) {
                LocalTime slotEnd = slotStart.plusMinutes(durationMinutes);

                LocalTime finalSlotStart = slotStart;
                boolean overlaps = newHours.stream().filter(a -> a.getStatus() != Status.CANCELLED).anyMatch(appointment -> {
                    LocalTime apptStart = appointment.getAppointmentDatetime().toLocalTime();
                    LocalTime apptEnd = apptStart.plusMinutes(appointment.getServiceOffering().getDuration());
                    return finalSlotStart.isBefore(apptEnd) && apptStart.isBefore(slotEnd);
                });

                LocalDateTime slotStartDateTime = date.atTime(slotStart);
                LocalDateTime slotEndDateTime = date.atTime(slotEnd);
                boolean blocked = timeOffs.stream().anyMatch(timeOff ->
                        slotStartDateTime.isBefore(timeOff.getEndDatetime()) && timeOff.getStartDatetime().isBefore(slotEndDateTime));

                if (!overlaps && !blocked) {
                    availableHours.add(slotStart);
                }

                slotStart = slotStart.plusMinutes(stepMinutes);
            }
        }
        return availableHours;
    }

}
