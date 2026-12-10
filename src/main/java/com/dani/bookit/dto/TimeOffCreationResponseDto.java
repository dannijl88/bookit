package com.dani.bookit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Resultado de crear un bloqueo. Incluye el bloqueo ya creado y las citas
 * activas que ya existian dentro del rango. Las citas NO se cancelan: el
 * propietario decide cita por cita desde el panel.
 */
@Getter @Setter
@AllArgsConstructor
@NoArgsConstructor
public class TimeOffCreationResponseDto {

    @Schema(description = "Bloqueo creado")
    private TimeOffResponseDto timeOff;

    @Schema(description = "Citas activas afectadas por el bloqueo; no se cancelan automaticamente")
    private List<AppointmentResponseDto> conflicts;

}
