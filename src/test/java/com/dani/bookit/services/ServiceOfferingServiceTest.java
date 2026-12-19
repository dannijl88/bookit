package com.dani.bookit.services;

import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.dto.ServiceOfferingRequestDto;
import com.dani.bookit.dto.ServiceOfferingResponseDto;
import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceEmployee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidBusinessSettingsException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.mappers.AppointmentMapper;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.ServiceEmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceOfferingServiceTest {

    @Mock
    private ServiceOfferingRepository repository;
    @Mock
    private BusinessRepository businessRepository;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private ServiceEmployeeRepository serviceEmployeeRepository;

    @InjectMocks
    private ServiceOfferingService serviceOfferingService;

    @Test
    void create_savesServiceAndAssociations_whenOwnerAndValidDuration(){
        Business business = business(1L, 1L);
        Employee ana = employee(2L, business);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45, List.of(2L));
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(ana));

        ServiceOfferingResponseDto result = serviceOfferingService.create(dto, 1L, 1L);

        assertThat(result.getName()).isEqualTo("Corte");
        assertThat(result.getDuration()).isEqualTo(45);
        assertThat(result.getEmployeeIds()).containsExactly(2L);
        verify(repository).save(any(ServiceOffering.class));
        verify(serviceEmployeeRepository).saveAll(anyList());
    }

    @Test
    void create_associatesAllBusinessEmployees_whenEmployeeIdsAreOmitted(){
        Business business = business(1L, 1L);
        Employee ana = employee(2L, business);
        Employee luis = employee(3L, business);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(employeeRepository.findByBusiness(business)).thenReturn(List.of(ana, luis));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(ana));
        when(employeeRepository.findById(3L)).thenReturn(Optional.of(luis));

        ServiceOfferingResponseDto result = serviceOfferingService.create(dto, 1L, 1L);

        assertThat(result.getEmployeeIds()).containsExactly(2L, 3L);
        ArgumentCaptor<List<ServiceEmployee>> captor = ArgumentCaptor.forClass(List.class);
        verify(serviceEmployeeRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
    }

    @Test
    void create_rejectsServiceWithoutEmployees(){
        Business business = business(1L, 1L);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45, List.of());
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> serviceOfferingService.create(dto, 1L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasMessageContaining("at least one employee");

        verify(repository, never()).save(any());
        verify(serviceEmployeeRepository, never()).saveAll(any());
    }

    @Test
    void create_rejectsEmployeeFromAnotherBusiness(){
        Business business = business(1L, 1L);
        Business other = business(2L, 2L);
        Employee foreign = employee(9L, other);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45, List.of(9L));
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(employeeRepository.findById(9L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> serviceOfferingService.create(dto, 1L, 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .extracting("code").isEqualTo("EMPLOYEE_NOT_FOUND");

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsServiceFromAnotherOwner(){
        Business business = business(1L, 99L);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45, List.of(2L));
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> serviceOfferingService.create(dto, 1L, 1L))
                .isInstanceOf(AccessDeniedCustomException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsDurationNotMultipleOfFive(){
        Business business = business(1L, 1L);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 42, List.of(2L));
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> serviceOfferingService.create(dto, 1L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasMessageContaining("multiple of 5");

        verify(repository, never()).save(any());
    }

    @Test
    void findByBusiness_exposesEmployeeIdsPerService(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));
        when(repository.findByBusinessAndActiveTrue(business)).thenReturn(List.of(service));
        when(repository.findServiceEmployeePairs(List.of(3L)))
                .thenReturn(List.<Object[]>of(new Object[]{3L, 2L}, new Object[]{3L, 5L}));

        List<ServiceOfferingResponseDto> result = serviceOfferingService.findByBusiness(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getEmployeeIds()).containsExactly(2L, 5L);
    }

    @Test
    void update_editsAllFieldsAndReplacesAssociations_whenOwner(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        Employee luis = employee(5L, business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));
        when(employeeRepository.findById(5L)).thenReturn(Optional.of(luis));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50, List.of(5L));

        ServiceOfferingResponseDto result = serviceOfferingService.update(dto, 3L, 1L);

        assertThat(result.getName()).isEqualTo("Corte VIP");
        assertThat(result.getDescription()).isEqualTo("Corte y peinado");
        assertThat(result.getPrice()).isEqualTo(35.0);
        assertThat(result.getDuration()).isEqualTo(50);
        assertThat(result.getEmployeeIds()).containsExactly(5L);
        verify(repository).save(service);
        verify(serviceEmployeeRepository).deleteByServiceOfferingId(3L);
        verify(serviceEmployeeRepository).saveAll(anyList());
    }

    @Test
    void update_keepsExistingAssociations_whenEmployeeIdsAreNull(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));
        when(serviceEmployeeRepository.findByServiceOfferingId(3L))
                .thenReturn(List.of(new ServiceEmployee(service, employee(2L, business))));
        when(repository.findEmployeeIdsByServiceId(3L)).thenReturn(List.of(2L));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50);

        ServiceOfferingResponseDto result = serviceOfferingService.update(dto, 3L, 1L);

        assertThat(result.getEmployeeIds()).containsExactly(2L);
        verify(serviceEmployeeRepository, never()).deleteByServiceOfferingId(any());
        verify(serviceEmployeeRepository, never()).saveAll(any());
    }

    @Test
    void update_rejectsEmptyAssociations(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50, List.of());

        assertThatThrownBy(() -> serviceOfferingService.update(dto, 3L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .extracting("code").isEqualTo("SERVICE_EMPLOYEES_REQUIRED");

        verify(repository, never()).save(any());
    }

    @Test
    void update_rejectsAnotherOwner_andDoesNotModifyService(){
        Business business = business(1L, 99L);
        ServiceOffering service = service(business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50, List.of(2L));

        assertThatThrownBy(() -> serviceOfferingService.update(dto, 3L, 1L))
                .isInstanceOf(AccessDeniedCustomException.class);

        assertThat(service.getName()).isEqualTo("Corte");
        assertThat(service.getDuration()).isEqualTo(30);
        verify(repository, never()).save(any());
    }

    @Test
    void update_rejectsDurationNotMultipleOfFive(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 42, List.of(2L));

        assertThatThrownBy(() -> serviceOfferingService.update(dto, 3L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void update_doesNotChangeAlreadyBookedAppointmentSnapshot(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        Appointment existing = appointment(service);
        when(repository.findById(3L)).thenReturn(Optional.of(service));
        Employee ana = employee(2L, business);
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(ana));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50, List.of(2L));
        serviceOfferingService.update(dto, 3L, 1L);

        // La cita ya reservada conserva nombre, duracion y precio originales.
        AppointmentResponseDto existingDto = AppointmentMapper.toDto(existing);
        assertThat(existingDto.getServiceOfferingName()).isEqualTo("Corte");
        assertThat(existingDto.getServiceOfferingDuration()).isEqualTo(30);
        assertThat(existingDto.getServiceOfferingPrice()).isEqualTo(20.0);

        // Una cita nueva creada despues usa los datos nuevos.
        Appointment newAppointment = appointment(service);
        AppointmentMapper.snapshotService(newAppointment, service);
        AppointmentResponseDto newDto = AppointmentMapper.toDto(newAppointment);
        assertThat(newDto.getServiceOfferingName()).isEqualTo("Corte VIP");
        assertThat(newDto.getServiceOfferingDuration()).isEqualTo(50);
        assertThat(newDto.getServiceOfferingPrice()).isEqualTo(35.0);
    }

    private Appointment appointment(ServiceOffering service){
        Employee employee = new Employee();
        employee.setId(2L);
        employee.setName("Ana");
        Appointment appointment = new Appointment();
        appointment.setId(50L);
        appointment.setAppointmentDatetime(LocalDateTime.of(2026, 6, 1, 10, 0));
        appointment.setServiceOffering(service);
        appointment.setEmployee(employee);
        appointment.setGuestName("Invitada");
        AppointmentMapper.snapshotService(appointment, service);
        return appointment;
    }

    private Business business(Long id, Long ownerId){
        User owner = new User();
        owner.setId(ownerId);
        Business business = new Business();
        business.setId(id);
        business.setOwner(owner);
        business.setActive(true);
        return business;
    }

    private Employee employee(Long id, Business business){
        Employee employee = new Employee();
        employee.setId(id);
        employee.setName("Empleado " + id);
        employee.setBusiness(business);
        employee.setActive(true);
        return employee;
    }

    private ServiceOffering service(Business business){
        ServiceOffering service = new ServiceOffering();
        service.setId(3L);
        service.setName("Corte");
        service.setDescription("Corte clasico");
        service.setPrice(20.0);
        service.setDuration(30);
        service.setActive(true);
        service.setBusiness(business);
        return service;
    }

}
