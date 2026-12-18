package com.dani.bookit.dto;

import com.dani.bookit.entities.Status;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
public class AppointmentResponseDto {

    private Long id;
    private LocalDateTime appointmentDateTime;
    private Status status;

    /**
     * Nombre de contacto unico: sale del cliente registrado o del invitado.
     * Evita exponer dos campos distintos (userId/userName) y el NPE cuando no
     * hay cliente.
     */
    @Schema(description = "Nombre visible del cliente registrado o del invitado")
    private String clientName;

    /**
     * Solo se rellena en los listados del propietario. En las respuestas que ve
     * un cliente estas propiedades se omiten del JSON (NON_NULL).
     */
    @Schema(description = "Telefono de contacto; solo en listados del propietario")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String clientPhone;

    @Schema(description = "Email de contacto; solo en listados del propietario")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String clientEmail;

    private Long serviceOfferingId;
    private String serviceOfferingName;
    @Schema(description = "Duracion del servicio en minutos", example = "45")
    private Integer serviceOfferingDuration;
    @Schema(description = "Precio del servicio en el momento de la cita", example = "25.0")
    private Double serviceOfferingPrice;
    private Long employeeId;
    private String employeeName;

}
