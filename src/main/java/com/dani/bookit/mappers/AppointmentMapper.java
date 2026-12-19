package com.dani.bookit.mappers;

import com.dani.bookit.dto.AppointmentRequestDto;
import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.entities.*;

public class AppointmentMapper {

    public static Appointment toEntity(AppointmentRequestDto dto, ServiceOffering service, Employee employee, User client){

        Appointment appointment = new Appointment();
        appointment.setAppointmentDatetime(dto.getAppointmentDateTime());
        appointment.setEmployee(employee);
        appointment.setServiceOffering(service);
        appointment.setClient(client);
        snapshotService(appointment, service);
        return appointment;

    }

    /** Copia los datos editables del servicio que no deben cambiar en la cita. */
    public static void snapshotService(Appointment appointment, ServiceOffering service){
        appointment.setServiceName(service.getName());
        appointment.setServiceDurationMinutes(service.getDuration());
        appointment.setServicePrice(service.getPrice());
    }

    /**
     * Respuesta segura para cualquier cliente: nunca incluye telefono ni email
     * de contacto. El nombre sale del cliente o del invitado.
     */
    public static AppointmentResponseDto toDto(Appointment appointment){

        return baseDto(appointment);

    }

    /**
     * Respuesta para los listados del propietario: anade telefono y email de
     * contacto (del cliente registrado o del invitado).
     */
    public static AppointmentResponseDto toOwnerDto(Appointment appointment){

        AppointmentResponseDto dto = baseDto(appointment);
        dto.setClientPhone(appointment.getContactPhone());
        dto.setClientEmail(appointment.getContactEmail());
        return dto;

    }

    private static AppointmentResponseDto baseDto(Appointment appointment){

        AppointmentResponseDto dto = new AppointmentResponseDto();
        dto.setId(appointment.getId());
        dto.setStatus(appointment.getStatus());
        dto.setAppointmentDateTime(appointment.getAppointmentDatetime());
        dto.setClientName(appointment.getContactName());
        dto.setEmployeeId(appointment.getEmployee().getId());
        dto.setEmployeeName(appointment.getEmployee().getName());
        dto.setServiceOfferingId(appointment.getServiceOffering().getId());
        ServiceOffering liveService = appointment.getServiceOffering();
        dto.setServiceOfferingName(appointment.getServiceName() != null
                ? appointment.getServiceName()
                : liveService.getName());
        dto.setServiceOfferingDuration(appointment.getServiceDurationMinutes() != null
                ? appointment.getServiceDurationMinutes()
                : liveService.getDuration());
        dto.setServiceOfferingPrice(appointment.getServicePrice() != null
                ? appointment.getServicePrice()
                : liveService.getPrice());
        return dto;

    }

}
