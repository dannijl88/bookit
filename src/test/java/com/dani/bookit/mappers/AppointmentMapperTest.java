package com.dani.bookit.mappers;

import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.Status;
import com.dani.bookit.entities.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class AppointmentMapperTest {

    private static final LocalDateTime SLOT = LocalDateTime.of(2026, 6, 1, 10, 0);

    @Test
    void toDto_usesClientNameAndHidesContact_whenAppointmentHasClient() {

        Appointment appointment = appointmentWithClient();

        AppointmentResponseDto dto = AppointmentMapper.toDto(appointment);

        assertThat(dto.getClientName()).isEqualTo("Ana");
        assertThat(dto.getClientPhone()).isNull();
        assertThat(dto.getClientEmail()).isNull();
        assertThat(dto.getServiceOfferingName()).isEqualTo("Corte");
        assertThat(dto.getEmployeeName()).isEqualTo("Lucía");
    }

    @Test
    void toDto_usesGuestNameAndHidesContact_whenAppointmentHasNoClient() {

        Appointment appointment = guestAppointment("Invitada", "600222333", "guest@mail.com");

        AppointmentResponseDto dto = AppointmentMapper.toDto(appointment);

        assertThat(dto.getClientName()).isEqualTo("Invitada");
        assertThat(dto.getClientPhone()).isNull();
        assertThat(dto.getClientEmail()).isNull();
    }

    @Test
    void toDto_doesNotThrow_whenGuestHasNoEmail() {

        Appointment appointment = guestAppointment("Invitada", "600222333", null);

        assertThatCode(() -> AppointmentMapper.toDto(appointment)).doesNotThrowAnyException();
        assertThat(AppointmentMapper.toDto(appointment).getClientName()).isEqualTo("Invitada");
    }

    @Test
    void toOwnerDto_exposesClientContact_whenAppointmentHasClient() {

        AppointmentResponseDto dto = AppointmentMapper.toOwnerDto(appointmentWithClient());

        assertThat(dto.getClientName()).isEqualTo("Ana");
        assertThat(dto.getClientPhone()).isEqualTo("600111222");
        assertThat(dto.getClientEmail()).isEqualTo("ana@mail.com");
    }

    @Test
    void toOwnerDto_exposesGuestContact_whenAppointmentHasNoClient() {

        AppointmentResponseDto dto = AppointmentMapper.toOwnerDto(
                guestAppointment("Invitada", "+34 600-222-333", "guest@mail.com"));

        assertThat(dto.getClientName()).isEqualTo("Invitada");
        assertThat(dto.getClientPhone()).isEqualTo("+34600222333");
        assertThat(dto.getClientEmail()).isEqualTo("guest@mail.com");
    }

    @Test
    void toOwnerDto_leavesEmailNull_whenGuestDidNotProvideIt() {

        AppointmentResponseDto dto = AppointmentMapper.toOwnerDto(
                guestAppointment("Invitada", "600222333", null));

        assertThat(dto.getClientEmail()).isNull();
        assertThat(dto.getClientPhone()).isEqualTo("+34600222333");
    }

    @Test
    void toDto_usesSnapshotInsteadOfLiveService_whenServiceWasEdited(){

        Appointment appointment = appointmentWithClient();
        ServiceOffering service = appointment.getServiceOffering();
        AppointmentMapper.snapshotService(appointment, service);
        // Simula que el servicio se edita despues de reservar la cita.
        service.setName("Corte VIP");
        service.setDuration(90);
        service.setPrice(40.0);

        AppointmentResponseDto dto = AppointmentMapper.toDto(appointment);

        assertThat(dto.getServiceOfferingName()).isEqualTo("Corte");
        assertThat(dto.getServiceOfferingDuration()).isEqualTo(45);
        assertThat(dto.getServiceOfferingPrice()).isEqualTo(20.0);
    }

    @Test
    void toDto_fallsBackToLiveService_whenSnapshotIsMissing(){

        Appointment appointment = appointmentWithClient();
        appointment.getServiceOffering().setDuration(45);
        appointment.getServiceOffering().setPrice(20.0);

        AppointmentResponseDto dto = AppointmentMapper.toDto(appointment);

        assertThat(dto.getServiceOfferingName()).isEqualTo("Corte");
        assertThat(dto.getServiceOfferingDuration()).isEqualTo(45);
        assertThat(dto.getServiceOfferingPrice()).isEqualTo(20.0);
    }

    private Appointment appointmentWithClient() {

        User client = new User();
        client.setId(10L);
        client.setName("Ana");
        client.setEmail("ana@mail.com");
        client.setPhone("600111222");

        Appointment appointment = baseAppointment();
        appointment.setClient(client);
        return appointment;
    }

    private Appointment guestAppointment(String name, String phone, String email) {

        Appointment appointment = baseAppointment();
        appointment.setGuestName(name);
        appointment.setGuestPhone(phone);
        appointment.setGuestEmail(email);
        return appointment;
    }

    private Appointment baseAppointment() {

        ServiceOffering service = new ServiceOffering();
        service.setId(3L);
        service.setName("Corte");
        service.setDuration(45);
        service.setPrice(20.0);

        Employee employee = new Employee();
        employee.setId(2L);
        employee.setName("Lucía");

        Appointment appointment = new Appointment();
        appointment.setId(50L);
        appointment.setStatus(Status.PENDING);
        appointment.setAppointmentDatetime(SLOT);
        appointment.setServiceOffering(service);
        appointment.setEmployee(employee);
        return appointment;
    }

}
