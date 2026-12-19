package com.dani.bookit.services;

import com.dani.bookit.dto.AgendaResponseDto;
import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.Status;
import com.dani.bookit.entities.TimeOff;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidAppointmentDateTimeException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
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
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class AgendaServiceTest {

    @Mock
    private BusinessRepository businessRepository;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private TimeOffRepository timeOffRepository;

    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");
    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    @Spy
    private Clock clock = Clock.fixed(TODAY.atTime(10, 0).atZone(ZONE).toInstant(), ZONE);

    @InjectMocks
    private AgendaService agendaService;

    private static final Long OWNER_ID = 1L;

    @Test
    void getAgenda_returnsAppointmentsAndTimeOffs_orderedByStart(){

        Business business = business(1L);
        Employee employee = employee(2L, business);
        ServiceOffering service = service(3L, business, 60);
        LocalDate from = TODAY.plusDays(1);
        LocalDate to = from.plusDays(6);
        Appointment first = appointment(10L, from.atTime(9, 0), Status.CONFIRMED, service, employee);
        Appointment second = appointment(11L, from.atTime(11, 0), Status.PENDING, service, employee);
        TimeOff timeOff = timeOff(20L, from.atTime(10, 0), from.atTime(10, 30), employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(appointmentRepository
                .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        business, from.atStartOfDay(), to.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(first, second));
        when(timeOffRepository
                .findByEmployee_BusinessAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                        business, to.plusDays(1).atStartOfDay(), from.atStartOfDay()))
                .thenReturn(List.of(timeOff));

        AgendaResponseDto result = agendaService.getAgenda(1L, from, to, null, false, OWNER_ID);

        assertThat(result.getFrom()).isEqualTo(from);
        assertThat(result.getTo()).isEqualTo(to);
        assertThat(result.getAppointments()).extracting("id").containsExactly(10L, 11L);
        assertThat(result.getAppointments().get(0).getServiceOfferingDuration()).isEqualTo(60);
        assertThat(result.getAppointments().get(0).getClientPhone()).isEqualTo("+34600111222");
        assertThat(result.getTimeOffs()).extracting("id").containsExactly(20L);
        assertThat(result.getTimeOffs().get(0).getEmployeeName()).isEqualTo("Ana");
    }

    @Test
    void getAgenda_excludesCancelledAppointments_byDefault(){

        Business business = business(1L);
        Employee employee = employee(2L, business);
        ServiceOffering service = service(3L, business, 30);
        LocalDate day = TODAY.plusDays(1);
        Appointment active = appointment(10L, day.atTime(9, 0), Status.CONFIRMED, service, employee);
        Appointment cancelled = appointment(11L, day.atTime(10, 0), Status.CANCELLED, service, employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(appointmentRepository
                .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        any(), any(), any()))
                .thenReturn(List.of(active, cancelled));
        when(timeOffRepository
                .findByEmployee_BusinessAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                        any(), any(), any()))
                .thenReturn(List.of());

        AgendaResponseDto result = agendaService.getAgenda(1L, day, day, null, false, OWNER_ID);

        assertThat(result.getAppointments()).extracting("id").containsExactly(10L);
    }

    @Test
    void getAgenda_includesCancelledAppointments_whenRequested(){

        Business business = business(1L);
        Employee employee = employee(2L, business);
        ServiceOffering service = service(3L, business, 30);
        LocalDate day = TODAY.plusDays(1);
        Appointment active = appointment(10L, day.atTime(9, 0), Status.CONFIRMED, service, employee);
        Appointment cancelled = appointment(11L, day.atTime(10, 0), Status.CANCELLED, service, employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(appointmentRepository
                .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        any(), any(), any()))
                .thenReturn(List.of(active, cancelled));
        when(timeOffRepository
                .findByEmployee_BusinessAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                        any(), any(), any()))
                .thenReturn(List.of());

        AgendaResponseDto result = agendaService.getAgenda(1L, day, day, null, true, OWNER_ID);

        assertThat(result.getAppointments()).extracting("id").containsExactly(10L, 11L);
    }

    @Test
    void getAgenda_filtersByEmployee_whenEmployeeIdIsProvided(){

        Business business = business(1L);
        Employee employee = employee(2L, business);
        ServiceOffering service = service(3L, business, 45);
        LocalDate day = TODAY.plusDays(1);
        Appointment appointment = appointment(10L, day.atTime(9, 0), Status.CONFIRMED, service, employee);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(appointmentRepository
                .findByEmployeeAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        employee, day.atStartOfDay(), day.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(appointment));
        when(timeOffRepository
                .findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                        employee, day.plusDays(1).atStartOfDay(), day.atStartOfDay()))
                .thenReturn(List.of());

        AgendaResponseDto result = agendaService.getAgenda(1L, day, day, 2L, false, OWNER_ID);

        assertThat(result.getAppointments()).extracting("id").containsExactly(10L);
        verify(appointmentRepository, never())
                .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        any(), any(), any());
    }

    @Test
    void getAgenda_throwsAccessDenied_whenBusinessBelongsToAnotherOwner(){

        Business business = business(1L);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> agendaService.getAgenda(1L, TODAY, TODAY, null, false, 99L))
                .isInstanceOf(AccessDeniedCustomException.class)
                .hasMessage("You don't have permission");

        verify(appointmentRepository, never())
                .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        any(), any(), any());
    }

    @Test
    void getAgenda_rejectsRangeLongerThanFourteenDays(){

        assertThatThrownBy(() ->
                agendaService.getAgenda(1L, TODAY, TODAY.plusDays(14), null, false, OWNER_ID))
                .isInstanceOf(InvalidAppointmentDateTimeException.class)
                .hasMessage("Agenda range cannot exceed 14 days");

        verify(businessRepository, never()).findById(any());
    }

    @Test
    void getAgenda_rejectsRangeWithToBeforeFrom(){

        assertThatThrownBy(() ->
                agendaService.getAgenda(1L, TODAY, TODAY.minusDays(1), null, false, OWNER_ID))
                .isInstanceOf(InvalidAppointmentDateTimeException.class)
                .hasMessage("Agenda 'to' date must be on or after 'from' date");

        verify(businessRepository, never()).findById(any());
    }

    @Test
    void getAgenda_usesToday_whenRangeIsOmitted(){

        Business business = business(1L);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(appointmentRepository
                .findByEmployee_BusinessAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        business, TODAY.atStartOfDay(), TODAY.plusDays(1).atStartOfDay()))
                .thenReturn(List.of());
        when(timeOffRepository
                .findByEmployee_BusinessAndStartDatetimeLessThanAndEndDatetimeGreaterThanOrderByStartDatetimeAsc(
                        business, TODAY.plusDays(1).atStartOfDay(), TODAY.atStartOfDay()))
                .thenReturn(List.of());

        AgendaResponseDto result = agendaService.getAgenda(1L, null, null, null, false, OWNER_ID);

        assertThat(result.getFrom()).isEqualTo(TODAY);
        assertThat(result.getTo()).isEqualTo(TODAY);
    }

    @Test
    void getAgenda_rejectsEmployeeFromAnotherBusiness(){

        Business business = business(1L);
        Business otherBusiness = business(2L);
        Employee employee = employee(2L, otherBusiness);

        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> agendaService.getAgenda(1L, TODAY, TODAY, 2L, false, OWNER_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Employee not found with id: 2");

        verify(appointmentRepository, never())
                .findByEmployeeAndAppointmentDatetimeGreaterThanEqualAndAppointmentDatetimeLessThanOrderByAppointmentDatetimeAsc(
                        any(), any(), any());
    }

    private User owner(){
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setName("Owner");
        owner.setEmail("owner@mail.com");
        return owner;
    }

    private Business business(Long id){
        Business business = new Business();
        business.setId(id);
        business.setName("Business " + id);
        business.setOwner(owner());
        return business;
    }

    private Employee employee(Long id, Business business){
        Employee employee = new Employee();
        employee.setId(id);
        employee.setName("Ana");
        employee.setActive(true);
        employee.setBusiness(business);
        return employee;
    }

    private ServiceOffering service(Long id, Business business, int duration){
        ServiceOffering service = new ServiceOffering();
        service.setId(id);
        service.setName("Corte");
        service.setDuration(duration);
        service.setBusiness(business);
        service.setActive(true);
        return service;
    }

    private Appointment appointment(Long id, LocalDateTime start, Status status,
                                    ServiceOffering service, Employee employee){
        Appointment appointment = new Appointment();
        appointment.setId(id);
        appointment.setAppointmentDatetime(start);
        appointment.setStatus(status);
        appointment.setServiceOffering(service);
        appointment.setEmployee(employee);
        appointment.setGuestName("Invitada");
        appointment.setGuestPhone("600111222");
        return appointment;
    }

    private TimeOff timeOff(Long id, LocalDateTime start, LocalDateTime end, Employee employee){
        TimeOff timeOff = new TimeOff();
        timeOff.setId(id);
        timeOff.setStartDatetime(start);
        timeOff.setEndDatetime(end);
        timeOff.setReason("Descanso");
        timeOff.setEmployee(employee);
        return timeOff;
    }

}
