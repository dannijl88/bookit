package com.dani.bookit.services;

import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.dto.ServiceOfferingRequestDto;
import com.dani.bookit.dto.ServiceOfferingResponseDto;
import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidBusinessSettingsException;
import com.dani.bookit.mappers.AppointmentMapper;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceOfferingServiceTest {

    @Mock
    private ServiceOfferingRepository repository;
    @Mock
    private BusinessRepository businessRepository;

    @InjectMocks
    private ServiceOfferingService serviceOfferingService;

    @Test
    void create_savesService_whenOwnerAndValidDuration(){
        Business business = business(1L, 1L);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        ServiceOfferingResponseDto result = serviceOfferingService.create(dto, 1L, 1L);

        assertThat(result.getName()).isEqualTo("Corte");
        assertThat(result.getDuration()).isEqualTo(45);
        verify(repository).save(any(ServiceOffering.class));
    }

    @Test
    void create_rejectsServiceFromAnotherOwner(){
        Business business = business(1L, 99L);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 45);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> serviceOfferingService.create(dto, 1L, 1L))
                .isInstanceOf(AccessDeniedCustomException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsDurationNotMultipleOfFive(){
        Business business = business(1L, 1L);
        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 42);
        when(businessRepository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> serviceOfferingService.create(dto, 1L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasMessageContaining("multiple of 5");

        verify(repository, never()).save(any());
    }

    @Test
    void update_editsAllFields_whenOwner(){
        Business business = business(1L, 1L);
        ServiceOffering service = service(business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50);

        ServiceOfferingResponseDto result = serviceOfferingService.update(dto, 3L, 1L);

        assertThat(result.getName()).isEqualTo("Corte VIP");
        assertThat(result.getDescription()).isEqualTo("Corte y peinado");
        assertThat(result.getPrice()).isEqualTo(35.0);
        assertThat(result.getDuration()).isEqualTo(50);
        verify(repository).save(service);
    }

    @Test
    void update_rejectsAnotherOwner_andDoesNotModifyService(){
        Business business = business(1L, 99L);
        ServiceOffering service = service(business);
        when(repository.findById(3L)).thenReturn(Optional.of(service));

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50);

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
                new ServiceOfferingRequestDto("Corte", "Corte clasico", 20.0, 42);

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

        ServiceOfferingRequestDto dto =
                new ServiceOfferingRequestDto("Corte VIP", "Corte y peinado", 35.0, 50);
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
