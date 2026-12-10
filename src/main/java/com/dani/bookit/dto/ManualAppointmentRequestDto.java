package com.dani.bookit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Cita creada manualmente por el propietario del negocio. Siempre es una cita
 * de invitado: el cliente no necesita cuenta y no se vincula a ningún usuario
 * existente por email.
 */
@Setter @Getter
@AllArgsConstructor
@NoArgsConstructor
public class ManualAppointmentRequestDto {

    @NotNull
    @Schema(description = "Empleado que atenderá la cita", example = "2")
    private Long employeeId;

    @NotNull
    @Schema(description = "Servicio reservado", example = "3")
    private Long serviceId;

    @NotNull
    @Schema(description = "Fecha y hora de inicio; debe ser futura y múltiplo de 5 minutos",
            example = "2026-10-15T10:35:00")
    private LocalDateTime appointmentDateTime;

    @NotBlank
    @Size(max = 255)
    @Schema(description = "Nombre del cliente", example = "María López")
    private String guestName;

    @NotBlank
    @Size(max = 255)
    @Schema(description = "Teléfono del cliente; se guarda normalizado", example = "+34 600 123 456")
    private String guestPhone;

    @Email
    @Size(max = 255)
    @Schema(description = "Email opcional para enviar la confirmación", example = "maria@example.com")
    private String guestEmail;

}
