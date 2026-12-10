package com.dani.bookit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

/**
 * Agenda del propietario para un rango de dias: citas (por defecto sin las
 * canceladas) y bloqueos de los empleados del negocio. Ambas listas llegan
 * ordenadas por hora de inicio.
 */
@Getter @Setter
@AllArgsConstructor
@NoArgsConstructor
public class AgendaResponseDto {

    @Schema(description = "Primer dia incluido en la agenda", example = "2026-10-15")
    private LocalDate from;

    @Schema(description = "Ultimo dia incluido en la agenda", example = "2026-10-21")
    private LocalDate to;

    @Schema(description = "Citas ordenadas por hora de inicio; sin canceladas salvo includeCancelled=true")
    private List<AppointmentResponseDto> appointments;

    @Schema(description = "Bloqueos de disponibilidad ordenados por hora de inicio")
    private List<TimeOffResponseDto> timeOffs;

}
