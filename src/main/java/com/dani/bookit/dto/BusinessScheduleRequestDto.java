package com.dani.bookit.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * Tramo de apertura del negocio. `endTime` debe ser posterior a `startTime`;
 * los solapes dentro del mismo dia se rechazan en el servicio.
 */
@Getter @Setter
@AllArgsConstructor
@NoArgsConstructor
public class BusinessScheduleRequestDto {

    @NotNull
    private DayOfWeek dayOfWeek;

    @NotNull
    private LocalTime startTime;

    @NotNull
    private LocalTime endTime;

}
