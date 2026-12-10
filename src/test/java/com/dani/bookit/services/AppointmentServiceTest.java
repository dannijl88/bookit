package com.dani.bookit.services;

import com.dani.bookit.dto.AppointmentRequestDto;
import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.dto.UpdateStatusDto;
import com.dani.bookit.entities.*;
import com.dani.bookit.events.EmailNotificationEvent;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidAppointmentDateTimeException;
import com.dani.bookit.exceptions.InvalidAppointmentStatusException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.exceptions.ScheduleOverlapException;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import com.dani.bookit.repositories.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AppointmentServiceTest {

    @Mock
    private AppointmentRepository repository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ServiceOfferingRepository serviceOfferingRepository;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private EmployeeScheduleRepository employeeScheduleRepository;
    @Mock
    private TimeOffRepository timeOffRepository;
    @Mock
    private AvailabilityService availabilityService;
    @Mock
    private BusinessRepository businessRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AppointmentService appointmentService;

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 5, 20, 10, 0);
    private static final LocalDateTime SLOT = NOW.plusDays(1);

    @Spy
    private Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);

    @Test
    void create_savesPendingAppointment_whenSlotIsAvailable(){

        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        AppointmentRequestDto dto = new AppointmentRequestDto(SLOT, 3L, 2L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of());
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate())).thenReturn(List.of(SLOT.toLocalTime()));

        AppointmentResponseDto result = appointmentService.create(dto, 10L);

        assertThat(result.getStatus()).isEqualTo(Status.PENDING);
        verify(repository).save(any(Appointment.class));
        verify(eventPublisher).publishEvent(any(EmailNotificationEvent.class));

        InOrder inOrder = inOrder(employeeRepository, employeeScheduleRepository, repository, timeOffRepository);
        inOrder.verify(employeeRepository).findByIdForUpdate(2L);
        inOrder.verify(employeeScheduleRepository).findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek());
        inOrder.verify(repository).findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any());
        inOrder.verify(timeOffRepository)
                .findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any());

    }

    @Test
    void create_throws_whenSlotIsNotAvailable(){
        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        AppointmentRequestDto dto = new AppointmentRequestDto(SLOT, 3L, 2L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate())).thenReturn(List.of());

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ScheduleOverlapException.class);

        verify(repository, never()).save(any());

    }

    @Test
    void create_rejectsSecondAppointment_whenItOverlapsFirstOneEvenIfSlotListContainsIt(){

        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        business.setSlotStepMinutes(30);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        LocalDateTime firstAppointment = SLOT.toLocalDate().atTime(10, 0);
        LocalDateTime secondAppointment = SLOT.toLocalDate().atTime(10, 30);
        Appointment existing = appointment(50L, Status.CONFIRMED, firstAppointment, serviceOffering, employee);
        AppointmentRequestDto dto = new AppointmentRequestDto(secondAppointment, 3L, 2L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any()))
                .thenReturn(List.of(existing));
        // La lista de huecos se falsea a propósito: aunque contenga las 10:30,
        // la validación del intervalo real debe rechazar el solape.
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate()))
                .thenReturn(List.of(secondAppointment.toLocalTime()));

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Slot not available");

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsAppointment_whenItDoesNotFitInSchedule(){

        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        LocalDateTime start = SLOT.toLocalDate().atTime(11, 30);
        AppointmentRequestDto dto = new AppointmentRequestDto(start, 3L, 2L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate()))
                .thenReturn(List.of(start.toLocalTime()));

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ScheduleOverlapException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsAppointment_whenTimeOffOverlaps(){

        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        LocalDateTime start = SLOT.toLocalDate().atTime(10, 30);
        AppointmentRequestDto dto = new AppointmentRequestDto(start, 3L, 2L);
        TimeOff timeOff = timeOff(SLOT.toLocalDate().atTime(10, 0), SLOT.toLocalDate().atTime(11, 0), employee);

        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of(timeOff));
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate()))
                .thenReturn(List.of(start.toLocalTime()));

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ScheduleOverlapException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_throws_whenAppointmentDateIsInThePast(){

        AppointmentRequestDto dto = new AppointmentRequestDto(NOW.minusDays(1), 3L, 2L);

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(InvalidAppointmentDateTimeException.class)
                .hasMessageContaining("future");

        verify(repository, never()).save(any());

    }

    @Test
    void create_throws_whenEmployeeIsInactive(){

        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        employee.setActive(false);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        AppointmentRequestDto dto = new AppointmentRequestDto(SLOT, 3L, 2L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Employee is not active");

        verify(repository, never()).save(any());

    }

    @Test
    void updateStatus_changesStatus_whenTransitionIsAllowed(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        AppointmentResponseDto result = appointmentService.updateStatus(50L, new UpdateStatusDto(Status.CONFIRMED), 1L);

        assertThat(result.getStatus()).isEqualTo(Status.CONFIRMED);
        verify(repository).save(appointment);
        verify(eventPublisher).publishEvent(any(EmailNotificationEvent.class));

    }

    @Test
    void updateStatus_throws_whenTransitionIsNotAllowed(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> appointmentService.updateStatus(50L, new UpdateStatusDto(Status.COMPLETED), 1L))
                .isInstanceOf(InvalidAppointmentStatusException.class);

        verify(repository, never()).save(any());

    }

    @Test
    void updateStatus_throws_whenUserIsNotTheOwner(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> appointmentService.updateStatus(50L, new UpdateStatusDto(Status.CONFIRMED), 999L))
                .isInstanceOf(AccessDeniedCustomException.class);

    }

    @Test
    void cancel_setsCancelled_whenClientOwnsAppointment(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(userRepository.findById(10L)).thenReturn(Optional.of(appointment.getClient()));
        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        AppointmentResponseDto result = appointmentService.cancel(50L, 10L);

        assertThat(result.getStatus()).isEqualTo(Status.CANCELLED);
        verify(repository).save(appointment);

    }

    @Test
    void cancel_throws_whenClientDoesNotOwnAppointment(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(userRepository.findById(999L)).thenReturn(Optional.of(user(999L, "Other", "other@mail.com")));
        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> appointmentService.cancel(50L, 999L))
                .isInstanceOf(AccessDeniedCustomException.class);

        verify(repository, never()).save(any());

    }

    @Test
    void cancel_throws_whenAppointmentIsCompleted(){

        Appointment appointment = appointment(50L, Status.COMPLETED);

        when(userRepository.findById(10L)).thenReturn(Optional.of(appointment.getClient()));
        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> appointmentService.cancel(50L, 10L))
                .isInstanceOf(InvalidAppointmentStatusException.class);

        verify(repository, never()).save(any());

    }

    @Test
    void updateStatus_notifiesConfirmation_toTheClient(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        appointmentService.updateStatus(50L, new UpdateStatusDto(Status.CONFIRMED), 1L);

        EmailNotificationEvent event = capturedEmail();
        assertThat(event.to()).isEqualTo("client@mail.com");
        assertThat(event.subject()).isEqualTo("Cita confirmada");
        assertThat(event.body()).contains("ha sido confirmada");

    }

    @Test
    void updateStatus_notifiesCancellationByBusiness_toTheClient(){

        Appointment appointment = appointment(50L, Status.PENDING);

        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        appointmentService.updateStatus(50L, new UpdateStatusDto(Status.CANCELLED), 1L);

        EmailNotificationEvent event = capturedEmail();
        assertThat(event.to()).isEqualTo("client@mail.com");
        assertThat(event.subject()).isEqualTo("Cita cancelada");
        assertThat(event.body()).contains("cancelada por el negocio");

    }

    @Test
    void updateStatus_notifiesCompletion_toTheClient(){

        Appointment appointment = appointment(50L, Status.CONFIRMED);

        when(repository.findById(50L)).thenReturn(Optional.of(appointment));

        appointmentService.updateStatus(50L, new UpdateStatusDto(Status.COMPLETED), 1L);

        EmailNotificationEvent event = capturedEmail();
        assertThat(event.subject()).isEqualTo("Cita completada");
        assertThat(event.body()).contains("completada");

    }

    @Test
    void updateStatus_doesNotPublishEmail_whenGuestHasNoEmail(){

        Appointment appointment = guestAppointment(Status.PENDING, null);
        when(repository.findById(60L)).thenReturn(Optional.of(appointment));

        AppointmentResponseDto result =
                appointmentService.updateStatus(60L, new UpdateStatusDto(Status.CONFIRMED), 1L);

        assertThat(result.getStatus()).isEqualTo(Status.CONFIRMED);
        verify(repository).save(appointment);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void updateStatus_notifiesGuestEmail_whenGuestProvidedIt(){

        Appointment appointment = guestAppointment(Status.PENDING, "guest@mail.com");
        when(repository.findById(60L)).thenReturn(Optional.of(appointment));

        appointmentService.updateStatus(60L, new UpdateStatusDto(Status.CONFIRMED), 1L);

        EmailNotificationEvent event = capturedEmail();
        assertThat(event.to()).isEqualTo("guest@mail.com");
        assertThat(event.subject()).isEqualTo("Cita confirmada");
    }

    @Test
    void cancel_throwsAccessDenied_whenAppointmentHasNoClient(){

        Appointment appointment = guestAppointment(Status.PENDING, "guest@mail.com");
        when(userRepository.findById(10L)).thenReturn(Optional.of(user(10L, "Client", "client@mail.com")));
        when(repository.findById(60L)).thenReturn(Optional.of(appointment));

        assertThatThrownBy(() -> appointmentService.cancel(60L, 10L))
                .isInstanceOf(AccessDeniedCustomException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void findByBusiness_exposesContactToOwner(){

        Business business = business(1L);
        Appointment appointment = guestAppointment(Status.PENDING, "guest@mail.com");
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(repository.findByEmployee_Business(eq(business), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(appointment)));

        Page<AppointmentResponseDto> result =
                appointmentService.findByBusiness(1L, 1L, PageRequest.of(0, 10));

        AppointmentResponseDto dto = result.getContent().get(0);
        assertThat(dto.getClientName()).isEqualTo("Invitada");
        assertThat(dto.getClientPhone()).isEqualTo("600222333");
        assertThat(dto.getClientEmail()).isEqualTo("guest@mail.com");
    }

    @Test
    void findByClient_hidesContactData(){

        User client = user(10L, "Client", "client@mail.com");
        Appointment appointment = appointment(50L, Status.PENDING);
        when(userRepository.findById(10L)).thenReturn(Optional.of(client));
        when(repository.findByClient(eq(client), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(appointment)));

        Page<AppointmentResponseDto> result =
                appointmentService.findByClient(10L, PageRequest.of(0, 10));

        AppointmentResponseDto dto = result.getContent().get(0);
        assertThat(dto.getClientName()).isEqualTo("Client");
        assertThat(dto.getClientPhone()).isNull();
        assertThat(dto.getClientEmail()).isNull();
    }

    private EmailNotificationEvent capturedEmail(){
        ArgumentCaptor<EmailNotificationEvent> captor = ArgumentCaptor.forClass(EmailNotificationEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    private User user(Long id, String name, String email){
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(email);
        return user;
    }

    private Business business(Long id){
        Business business = new Business();
        business.setId(id);
        business.setName("Business " + id);
        User owner = user(1L, "Owner", "owner@mail.com");
        business.setOwner(owner);
        return business;
    }

    private Employee employee(Long id, String name, Business business){
        Employee employee = new Employee();
        employee.setId(id);
        employee.setName(name);
        employee.setBusiness(business);
        return employee;
    }

    private ServiceOffering serviceOffering(Long id, String name, Business business){
        ServiceOffering serviceOffering = new ServiceOffering();
        serviceOffering.setId(id);
        serviceOffering.setName(name);
        serviceOffering.setBusiness(business);
        serviceOffering.setDuration(60);
        return serviceOffering;
    }

    private Appointment appointment(Long id, Status status){
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        return appointment(id, status, SLOT, serviceOffering, employee);
    }

    private Appointment appointment(Long id, Status status, LocalDateTime start,
                                    ServiceOffering serviceOffering, Employee employee){
        Appointment appointment = new Appointment();
        appointment.setId(id);
        appointment.setStatus(status);
        appointment.setEmployee(employee);
        appointment.setClient(user(10L, "Client", "client@mail.com"));
        appointment.setServiceOffering(serviceOffering);
        appointment.setAppointmentDatetime(start);
        return appointment;
    }

    private Appointment guestAppointment(Status status, String email){
        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        Appointment appointment = new Appointment();
        appointment.setId(60L);
        appointment.setStatus(status);
        appointment.setAppointmentDatetime(SLOT);
        appointment.setEmployee(employee);
        appointment.setServiceOffering(serviceOffering);
        appointment.setGuestName("Invitada");
        appointment.setGuestPhone("600222333");
        appointment.setGuestEmail(email);
        return appointment;
    }

    private EmployeeSchedule schedule(Employee employee, int startHour, int endHour){
        EmployeeSchedule schedule = new EmployeeSchedule();
        schedule.setEmployee(employee);
        schedule.setDayOfWeek(SLOT.getDayOfWeek());
        schedule.setStartTime(LocalTime.of(startHour, 0));
        schedule.setEndTime(LocalTime.of(endHour, 0));
        return schedule;
    }

    private TimeOff timeOff(LocalDateTime start, LocalDateTime end, Employee employee){
        TimeOff timeOff = new TimeOff();
        timeOff.setStartDatetime(start);
        timeOff.setEndDatetime(end);
        timeOff.setEmployee(employee);
        return timeOff;
    }

}
