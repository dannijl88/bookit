package com.dani.bookit.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.DayOfWeek;
import java.util.List;

/**
 * Copia los turnos de un dia de la semana del profesional a uno o varios dias.
 * Si algun dia destino ya tiene turnos, el servicio exige `overwrite = true`
 * para sustituirlos; si no, no modifica nada y responde
 * `SCHEDULE_OVERWRITE_REQUIRED`.
 */
@Getter @Setter
@AllArgsConstructor
@NoArgsConstructor
public class CopyScheduleDayRequestDto {

    @NotNull
    private DayOfWeek sourceDay;

    @NotEmpty
    private List<@NotNull DayOfWeek> targetDays;

    private boolean overwrite;

}
