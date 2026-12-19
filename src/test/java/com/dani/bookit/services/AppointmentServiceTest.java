package com.dani.bookit.services;

import com.dani.bookit.dto.AppointmentRequestDto;
import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.dto.ManualAppointmentRequestDto;
import com.dani.bookit.dto.UpdateStatusDto;
import com.dani.bookit.entities.*;
import com.dani.bookit.events.EmailNotificationEvent;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidAppointmentDateTimeException;
import com.dani.bookit.exceptions.InvalidAppointmentStatusException;
import com.dani.bookit.exceptions.InvalidPhoneException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.exceptions.ScheduleOverlapException;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import com.dani.bookit.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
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

    @BeforeEach
    void allowServiceEmployeeByDefault() {
        lenient().when(serviceOfferingRepository.existsServiceEmployee(any(), any()))
                .thenReturn(true);
    }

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
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of());
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate())).thenReturn(List.of());

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Start time does not match an available slot");

        verify(availabilityService).getAvailableSlots(2L, 3L, SLOT.toLocalDate());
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
                .hasMessage("Slot already occupied by another appointment");

        // La lista de huecos sí se consultó (y contenía las 10:30): el rechazo
        // viene de la validación del intervalo real, no de un hueco ausente.
        verify(availabilityService).getAvailableSlots(2L, 3L, SLOT.toLocalDate());
        // Y esa validación ocurre después del bloqueo pesimista del empleado.
        // (El solape se detecta antes de consultar los bloqueos, por eso aquí
        // solo comprobamos el orden hasta la lectura de citas).
        InOrder inOrder = inOrder(employeeRepository, employeeScheduleRepository, repository);
        inOrder.verify(employeeRepository).findByIdForUpdate(2L);
        inOrder.verify(employeeScheduleRepository).findByEmployeeAndDayOfWeek(employee, SLOT.getDayOfWeek());
        inOrder.verify(repository).findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any());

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
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Appointment time is outside the professional's schedule");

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
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Slot blocked by the business");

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
        assertThat(dto.getClientPhone()).isEqualTo("+34600222333");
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

    @Test
    void createManual_savesConfirmedGuestAppointment_andSendsConfirmation(){

        Business business = business(1L);
        business.setSlotStepMinutes(30);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        LocalDateTime start = SLOT.toLocalDate().atTime(10, 35);
        ManualAppointmentRequestDto dto = manualDto(start, "guest@mail.com");

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, start.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of());

        AppointmentResponseDto result = appointmentService.createManual(1L, dto, 1L);

        assertThat(result.getStatus()).isEqualTo(Status.CONFIRMED);
        assertThat(result.getClientName()).isEqualTo("Invitada");
        assertThat(result.getClientPhone()).isEqualTo("+34600222333");
        assertThat(result.getClientEmail()).isEqualTo("guest@mail.com");

        ArgumentCaptor<Appointment> captor = ArgumentCaptor.forClass(Appointment.class);
        verify(repository).save(captor.capture());
        Appointment saved = captor.getValue();
        assertThat(saved.getClient()).isNull();
        assertThat(saved.getStatus()).isEqualTo(Status.CONFIRMED);
        assertThat(saved.getGuestName()).isEqualTo("Invitada");
        assertThat(saved.getGuestPhone()).isEqualTo("+34600222333");
        assertThat(saved.getGuestEmail()).isEqualTo("guest@mail.com");
        assertThat(saved.getAppointmentDatetime()).isEqualTo(start);

        EmailNotificationEvent event = capturedEmail();
        assertThat(event.to()).isEqualTo("guest@mail.com");
        assertThat(event.subject()).isEqualTo("Cita confirmada");

        // 10:35 no es múltiplo del paso 30: la cita manual no está limitada a
        // la lista de huecos sugeridos y no la consulta.
        verify(availabilityService, never()).getAvailableSlots(any(), any(), any());
    }

    @Test
    void createManual_rejectsInvalidGuestPhoneWithInvalidPhoneCode(){
        Business business = business(1L);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        ManualAppointmentRequestDto dto = new ManualAppointmentRequestDto(
                2L, 3L, SLOT, "Invitada", "600 CALL 222", null);

        assertThatThrownBy(() -> appointmentService.createManual(1L, dto, 1L))
                .isInstanceOf(InvalidPhoneException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_PHONE");

        verify(employeeRepository, never()).findByIdForUpdate(any());
        verify(repository, never()).save(any());
    }

    @Test
    void createManual_doesNotPublishEmail_whenGuestHasNoEmail(){

        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        LocalDateTime start = SLOT.toLocalDate().atTime(10, 35);
        ManualAppointmentRequestDto dto = manualDto(start, null);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, start.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of());

        AppointmentResponseDto result = appointmentService.createManual(1L, dto, 1L);

        assertThat(result.getStatus()).isEqualTo(Status.CONFIRMED);
        assertThat(result.getClientEmail()).isNull();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void createManual_rejectsTimeThatIsNotMultipleOfFiveMinutes(){

        Business business = business(1L);
        LocalDateTime start = SLOT.toLocalDate().atTime(10, 32);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> appointmentService.createManual(1L, manualDto(start, null), 1L))
                .isInstanceOf(InvalidAppointmentDateTimeException.class)
                .hasMessage("Appointment time must be a multiple of 5 minutes");

        verify(employeeRepository, never()).findByIdForUpdate(any());
        verify(repository, never()).save(any());
    }

    @Test
    void createManual_rejectsPastDate(){

        Business business = business(1L);
        LocalDateTime start = NOW.minusHours(1);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> appointmentService.createManual(1L, manualDto(start, null), 1L))
                .isInstanceOf(InvalidAppointmentDateTimeException.class)
                .hasMessage("Appointment date must be in the future");

        verify(employeeRepository, never()).findByIdForUpdate(any());
        verify(repository, never()).save(any());
    }

    @Test
    void createManual_throwsAccessDenied_whenBusinessBelongsToAnotherOwner(){

        Business business = business(1L);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> appointmentService.createManual(1L, manualDto(SLOT, null), 99L))
                .isInstanceOf(AccessDeniedCustomException.class)
                .hasMessage("You don't have permission");

        verify(employeeRepository, never()).findByIdForUpdate(any());
        verify(repository, never()).save(any());
    }

    @Test
    void createManual_rejectsPartialOverlapWithActiveAppointment(){

        Business business = business(1L);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        LocalDateTime first = SLOT.toLocalDate().atTime(10, 0);
        LocalDateTime second = SLOT.toLocalDate().atTime(10, 30);
        Appointment existing = appointment(50L, Status.CONFIRMED, first, serviceOffering, employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, second.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any()))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() -> appointmentService.createManual(1L, manualDto(second, null), 1L))
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Slot already occupied by another appointment");

        verify(repository, never()).save(any());
    }

    @Test
    void createManual_rejectsAppointmentInsideConfiguredMargin(){

        Business business = business(1L);
        business.setAppointmentMarginMinutes(10);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        serviceOffering.setDuration(30);
        LocalDateTime first = SLOT.toLocalDate().atTime(10, 0);
        LocalDateTime insideMargin = SLOT.toLocalDate().atTime(10, 35);
        Appointment existing = appointment(50L, Status.CONFIRMED, first, serviceOffering, employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, insideMargin.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any()))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() ->
                appointmentService.createManual(1L, manualDto(insideMargin, null), 1L))
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Slot already occupied by another appointment");

        verify(repository, never()).save(any());
    }

    @Test
    void createManual_allowsAppointmentWhenConfiguredMarginIsRespected(){

        Business business = business(1L);
        business.setAppointmentMarginMinutes(10);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        serviceOffering.setDuration(30);
        LocalDateTime first = SLOT.toLocalDate().atTime(10, 0);
        LocalDateTime afterMargin = SLOT.toLocalDate().atTime(10, 40);
        Appointment existing = appointment(50L, Status.CONFIRMED, first, serviceOffering, employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, afterMargin.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any()))
                .thenReturn(List.of(existing));
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of());

        AppointmentResponseDto result =
                appointmentService.createManual(1L, manualDto(afterMargin, null), 1L);

        assertThat(result.getStatus()).isEqualTo(Status.CONFIRMED);
        verify(repository).save(any(Appointment.class));
    }

    @Test
    void create_rejectsAppointmentInsideConfiguredMargin(){

        User client = user(10L, "Client", "client@mail.com");
        Business business = business(1L);
        business.setSlotStepMinutes(30);
        business.setAppointmentMarginMinutes(10);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        serviceOffering.setDuration(30);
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
        when(availabilityService.getAvailableSlots(2L, 3L, SLOT.toLocalDate()))
                .thenReturn(List.of(secondAppointment.toLocalTime()));

        assertThatThrownBy(() -> appointmentService.create(dto, 10L))
                .isInstanceOf(ScheduleOverlapException.class)
                .hasMessage("Slot already occupied by another appointment");

        verify(repository, never()).save(any());
    }

    @Test
    void createManual_usesSnapshotDurationOfExistingAppointment(){

        Business business = business(1L);
        business.setAppointmentMarginMinutes(0);
        Employee employee = employee(2L, "Ana", business);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", business);
        serviceOffering.setDuration(60);
        LocalDateTime existingStart = SLOT.toLocalDate().atTime(10, 0);
        LocalDateTime newStart = SLOT.toLocalDate().atTime(10, 30);
        Appointment existing = appointment(50L, Status.CONFIRMED, existingStart, serviceOffering, employee);
        // La cita antigua conserva una duracion de 30 aunque el servicio ahora dure 60.
        existing.setServiceDurationMinutes(30);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));
        when(employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, newStart.getDayOfWeek()))
                .thenReturn(List.of(schedule(employee, 9, 12)));
        when(repository.findByEmployeeAndAppointmentDatetimeBetween(any(), any(), any()))
                .thenReturn(List.of(existing));
        when(timeOffRepository.findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(any(), any(), any()))
                .thenReturn(List.of());

        AppointmentResponseDto result =
                appointmentService.createManual(1L, manualDto(newStart, null), 1L);

        assertThat(result.getStatus()).isEqualTo(Status.CONFIRMED);
        // La cita nueva guarda la duracion actual (60) como su propia instantanea.
        assertThat(result.getServiceOfferingDuration()).isEqualTo(60);
        verify(repository).save(any(Appointment.class));
    }

    @Test
    void createManual_rejectsEmployeeFromAnotherBusiness(){

        Business pathBusiness = business(1L);
        Business otherBusiness = business(2L);
        Employee employee = employee(2L, "Ana", otherBusiness);
        ServiceOffering serviceOffering = serviceOffering(3L, "Corte", otherBusiness);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(pathBusiness));
        when(serviceOfferingRepository.findById(3L)).thenReturn(Optional.of(serviceOffering));
        when(employeeRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> appointmentService.createManual(1L, manualDto(SLOT, null), 1L))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(repository, never()).save(any());
    }

    private ManualAppointmentRequestDto manualDto(LocalDateTime start, String email){
        return new ManualAppointmentRequestDto(2L, 3L, start, "Invitada", "+34 600-222-333", email);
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
