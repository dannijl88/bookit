package com.dani.bookit.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Setter @Getter
@AllArgsConstructor
@NoArgsConstructor
public class BusinessResponseDto {

    private Long id;
    private String name;
    private String address;
    private String phone;
    private String category;
    private String openingHours;
    private Integer slotStepMinutes;
    private Integer appointmentMarginMinutes;
    private String timeZone;
    private Boolean active;
    private Long ownerId;
    private String ownerName;
    private String slug;

    /** Turnos estructurados de apertura; vacio si el negocio usa openingHours. */
    private List<BusinessScheduleResponseDto> shifts = new ArrayList<>();

}
