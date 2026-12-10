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
        return appointment;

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
        dto.setServiceOfferingName(appointment.getServiceOffering().getName());
        dto.setServiceOfferingDuration(appointment.getServiceOffering().getDuration());
        return dto;

    }

}
