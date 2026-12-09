package com.dani.bookit.services;

import com.dani.bookit.entities.*;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AvailabilityServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private ServiceOfferingRepository serviceOfferingRepository;
    @Mock
    private EmployeeScheduleRepository employeeScheduleRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private TimeOffRepository timeOffRepository;

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    @Spy
    private Clock clock = Clock.fixed(TODAY.atTime(10, 0).atZone(ZONE).toInstant(), ZONE);

    @InjectMocks
    private AvailabilityService availabilityService;

    @Test
    void returnAllSlots_whenNoAppointments(){


        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(),any())).thenReturn(List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0));

    }

    @Test
    void usesThirtyMinuteStep_whenBusinessStepIsConfigured(){

        EmployeeSchedule employeeSchedule = schedule(9, 12);
        Business business = business(1L);
        business.setSlotStepMinutes(30);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 30);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 30), LocalTime.of(10, 0),
                LocalTime.of(10, 30), LocalTime.of(11, 0), LocalTime.of(11, 30));
    }

    @Test
    void usesFifteenMinuteStep_whenBusinessStepIsConfigured(){

        EmployeeSchedule employeeSchedule = schedule(9, 10);
        Business business = business(1L);
        business.setSlotStepMinutes(15);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 30);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 15), LocalTime.of(9, 30));
    }

    @Test
    void fallsBackToServiceDuration_whenBusinessStepIsNull(){

        EmployeeSchedule employeeSchedule = schedule(9, 12);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 45);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 45),
                LocalTime.of(10, 30), LocalTime.of(11, 15));
    }

    @Test
    void returnsNoSlots_whenServiceDoesNotFitInSchedule(){

        EmployeeSchedule employeeSchedule = schedule(9, 9);
        employeeSchedule.setEndTime(LocalTime.of(9, 20));
        Business business = business(1L);
        business.setSlotStepMinutes(15);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 30);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).isEmpty();
    }

    @Test
    void excludesSlot_whenAppointmentOverlaps(){

        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(11, 0), Status.PENDING, serviceOffering);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(),any())).thenReturn(List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(10, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0));

    }

    @Test
    void includesSlot_whenAppointmentIsCancelled(){

        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(11, 0), Status.CANCELLED, serviceOffering);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(),any())).thenReturn(List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0),
                LocalTime.of(12, 0), LocalTime.of(13, 0));

    }

    @Test
    void excludesTwoSlots_whenAppointmentPartiallyOverlaps(){

        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(10, 30), Status.PENDING, serviceOffering);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(),any())).thenReturn(List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(13, 0));

    }

    @Test
    void throws_whenEmployeeIsInactive(){

        Business business = business(1L);
        Employee employee = employee(business);
        employee.setActive(false);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));

        assertThatThrownBy(() -> availabilityService.getAvailableSlots(1L, 1L, date))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Employee is not active");

    }

    @Test
    void throws_whenServiceOfferingIsInactive(){

        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        serviceOffering.setActive(false);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));

        assertThatThrownBy(() -> availabilityService.getAvailableSlots(1L, 1L, date))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Service offering is not active");

    }

    @Test
    void throws_whenBusinessIsInactive(){

        Business business = business(1L);
        business.setActive(false);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));

        assertThatThrownBy(() -> availabilityService.getAvailableSlots(1L, 1L, date))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Business is not active");

    }

    @Test
    void throws_whenDateIsInThePast(){

        LocalDate date = TODAY.minusDays(1);

        assertThatThrownBy(() -> availabilityService.getAvailableSlots(1L, 1L, date))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("past date");

    }

    @Test
    void excludesAllSlots_whenTimeOffCoversTheWholeDay(){

        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        TimeOff timeOff = timeOff(date.atTime(0, 0), date.atTime(23, 59));

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any())).thenReturn(List.of(timeOff));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).isEmpty();

    }

    @Test
    void excludesOnlyOverlappingSlots_whenTimeOffCoversPartOfTheDay(){

        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        TimeOff timeOff = timeOff(date.atTime(10, 0), date.atTime(12, 0));

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any())).thenReturn(List.of(timeOff));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(13, 0));

    }

    @Test
    void includesSlot_whenAppointmentAndTimeOffDoNotOverlap(){

        EmployeeSchedule employeeSchedule = schedule(9, 14);
        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        TimeOff timeOff = timeOff(date.atTime(12, 0), date.atTime(14, 0));

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek())).thenReturn(List.of(employeeSchedule));
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any())).thenReturn(List.of(timeOff));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0));

    }

    private EmployeeSchedule schedule(int startHour, int endHour){
        EmployeeSchedule schedule = new EmployeeSchedule();
        schedule.setStartTime(LocalTime.of(startHour, 0));
        schedule.setEndTime(LocalTime.of(endHour, 0));
        return schedule;
    }

    private Business business(Long id){
        Business business = new Business();
        business.setId(id);
        return business;
    }

    private Employee employee(Business business){
        Employee employee = new Employee();
        employee.setBusiness(business);
        return employee;
    }

    private ServiceOffering serviceOffering(Business business, int duration){
        ServiceOffering serviceOffering = new ServiceOffering();
        serviceOffering.setBusiness(business);
        serviceOffering.setDuration(duration);
        return serviceOffering;
    }

    private Appointment appointment(LocalDateTime appointmentDatetime, Status status, ServiceOffering serviceOffering){
        Appointment appointment = new Appointment();
        appointment.setAppointmentDatetime(appointmentDatetime);
        appointment.setStatus(status);
        appointment.setServiceOffering(serviceOffering);
        return appointment;
    }

    private TimeOff timeOff(LocalDateTime start, LocalDateTime end){
        TimeOff timeOff = new TimeOff();
        timeOff.setStartDatetime(start);
        timeOff.setEndDatetime(end);
        return timeOff;
    }

}
