package com.dani.bookit.services;

import com.dani.bookit.entities.*;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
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

    @BeforeEach
    void allowServiceEmployeeByDefault() {
        lenient().when(serviceOfferingRepository.existsServiceEmployee(any(), any()))
                .thenReturn(true);
    }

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 15), LocalTime.of(9, 30));
    }

    @Test
    void usesFifteenMinuteDefault_whenBusinessStepIsNull(){

        EmployeeSchedule employeeSchedule = schedule(9, 11);
        Business business = business(1L);
        business.setSlotStepMinutes(null);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 15), LocalTime.of(9, 30),
                LocalTime.of(9, 45), LocalTime.of(10, 0));
    }

    @Test
    void usesFiveMinuteStep_withTenMinuteService(){

        EmployeeSchedule employeeSchedule = schedule(9, 10);
        Business business = business(1L);
        business.setSlotStepMinutes(5);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 10);
        LocalDate date = TODAY.plusDays(1);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 5), LocalTime.of(9, 10),
                LocalTime.of(9, 15), LocalTime.of(9, 20), LocalTime.of(9, 25),
                LocalTime.of(9, 30), LocalTime.of(9, 35), LocalTime.of(9, 40),
                LocalTime.of(9, 45), LocalTime.of(9, 50));
    }

    @Test
    void fortyFiveMinuteService_withThirtyMinuteStep_andMarginZero_doesNotOverlap(){

        EmployeeSchedule employeeSchedule = schedule(9, 12);
        Business business = business(1L);
        business.setSlotStepMinutes(30);
        business.setAppointmentMarginMinutes(0);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 45);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(9, 0), Status.CONFIRMED, serviceOffering);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        // 09:00 esta ocupada; 09:30 solaparia con la cita de 45 min; la
        // siguiente hora valida empieza a las 10:00 y 11:30 ya no cabe.
        assertThat(slots).containsExactly(
                LocalTime.of(10, 0), LocalTime.of(10, 30), LocalTime.of(11, 0));
    }

    @Test
    void fortyFiveMinuteService_doesNotOfferStartWhoseEndExceedsSchedule(){

        EmployeeSchedule employeeSchedule = schedule(9, 10);
        Business business = business(1L);
        business.setSlotStepMinutes(15);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 45);
        LocalDate date = TODAY.plusDays(1);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        // 09:15 termina justo a las 10:00; 09:30 terminaria a las 10:15.
        assertThat(slots).containsExactly(LocalTime.of(9, 0), LocalTime.of(9, 15));
    }

    @Test
    void marginZero_allowsAppointmentToStartExactlyWhenPreviousEnds(){

        EmployeeSchedule employeeSchedule = schedule(9, 13);
        Business business = business(1L);
        business.setSlotStepMinutes(15);
        business.setAppointmentMarginMinutes(0);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(10, 0), Status.CONFIRMED, serviceOffering);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        // La cita ocupa 10:00-11:00: 09:00-10:00 puede terminar justo cuando
        // empieza y 11:00 puede empezar justo cuando termina.
        assertThat(slots).contains(
                LocalTime.of(9, 0), LocalTime.of(11, 0), LocalTime.of(12, 0));
        assertThat(slots).doesNotContain(LocalTime.of(10, 0));
    }

    @Test
    void marginTen_keepsPreviousAppointmentSlotAndMarginUnavailable(){

        EmployeeSchedule employeeSchedule = schedule(9, 13);
        Business business = business(1L);
        business.setSlotStepMinutes(15);
        business.setAppointmentMarginMinutes(10);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 30);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(10, 0), Status.CONFIRMED, serviceOffering);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(9, 15),
                LocalTime.of(10, 45), LocalTime.of(11, 0), LocalTime.of(11, 15),
                LocalTime.of(11, 30), LocalTime.of(11, 45), LocalTime.of(12, 0),
                LocalTime.of(12, 15), LocalTime.of(12, 30));
    }

    @Test
    void supportsSplitScheduleWithMultipleShifts(){

        EmployeeSchedule morning = schedule(9, 12);
        EmployeeSchedule afternoon = schedule(15, 18);
        Business business = business(1L);
        business.setSlotStepMinutes(60);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);

        stub(date, employee, serviceOffering, List.of(morning, afternoon), List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0),
                LocalTime.of(15, 0), LocalTime.of(16, 0), LocalTime.of(17, 0));
    }

    @Test
    void appointmentUsesSnapshotDuration_whenServiceDurationWasEditedLater(){

        EmployeeSchedule employeeSchedule = schedule(9, 12);
        Business business = business(1L);
        business.setSlotStepMinutes(30);
        business.setAppointmentMarginMinutes(0);
        Employee employee = employee(business);
        // El servicio ahora dura 60, pero la cita reservada tenia instantanea de 30.
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);
        Appointment appointment = appointment(date.atTime(10, 0), Status.CONFIRMED, serviceOffering);
        appointment.setServiceDurationMinutes(30);

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        // La cita antigua termina a las 10:30, por lo que su hueco de 10:00
        // queda libre y 10:30 puede empezar.
        assertThat(slots).contains(LocalTime.of(10, 30));
    }

    @Test
    void excludesPastSlotsOfToday_usingBusinessClock(){

        EmployeeSchedule employeeSchedule = schedule(9, 13);
        Business business = business(1L);
        business.setSlotStepMinutes(60);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);

        stub(TODAY, employee, serviceOffering, List.of(employeeSchedule), List.of());

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, TODAY);

        // El reloj esta fijado a las 10:00: 09:00 y 10:00 ya no se ofrecen.
        assertThat(slots).containsExactly(
                LocalTime.of(11, 0), LocalTime.of(12, 0));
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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of(appointment));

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
    void throws_whenEmployeeDoesNotOfferTheService(){

        Business business = business(1L);
        Employee employee = employee(business);
        ServiceOffering serviceOffering = serviceOffering(business, 60);
        LocalDate date = TODAY.plusDays(1);

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(serviceOfferingRepository.existsServiceEmployee(any(), any())).thenReturn(false);

        assertThatThrownBy(() -> availabilityService.getAvailableSlots(1L, 1L, date))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("does not offer");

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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());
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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());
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

        stub(date, employee, serviceOffering, List.of(employeeSchedule), List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any())).thenReturn(List.of(timeOff));

        List<LocalTime> slots = availabilityService.getAvailableSlots(1L, 1L, date);

        assertThat(slots).containsExactly(
                LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0));

    }

    private void stub(LocalDate date, Employee employee, ServiceOffering serviceOffering,
                      List<EmployeeSchedule> schedules, List<Appointment> appointments) {
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(employee));
        when(serviceOfferingRepository.findById(1L)).thenReturn(Optional.of(serviceOffering));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, date.getDayOfWeek()))
                .thenReturn(schedules);
        when(appointmentRepository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any()))
                .thenReturn(appointments);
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
        business.setActive(true);
        // 60 min reproduce el paso horario que usaban la mayoria de pruebas;
        // las pruebas especificas de paso lo sobrescriben.
        business.setSlotStepMinutes(60);
        return business;
    }

    private Employee employee(Business business){
        Employee employee = new Employee();
        employee.setBusiness(business);
        employee.setActive(true);
        return employee;
    }

    private ServiceOffering serviceOffering(Business business, int duration){
        ServiceOffering serviceOffering = new ServiceOffering();
        serviceOffering.setBusiness(business);
        serviceOffering.setDuration(duration);
        serviceOffering.setActive(true);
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
