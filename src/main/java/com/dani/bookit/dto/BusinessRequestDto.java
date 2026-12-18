package com.dani.bookit.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
public class BusinessRequestDto {

    @NotBlank
    private String name;

    @NotBlank
    private String address;

    @NotBlank
    private String phone;

    @NotBlank
    private String category;

    @NotBlank
    private String openingHours;

    /** Opciones permitidas: 5, 10, 15, 20, 30 o 60 minutos. */
    @Min(5)
    @Max(120)
    private Integer slotStepMinutes;

    /** Minutos extra tras cada cita antes de que empiece la siguiente. */
    private Integer appointmentMarginMinutes;

    /**
     * Enlace público. En el alta es opcional (si falta se genera desde el
     * nombre). En la edición, null o vacío significa "no cambiar".
     */
    @Size(max = 80)
    private String slug;

    /** Constructor histórico (sin margen) para pruebas y llamadas existentes. */
    public BusinessRequestDto(String name, String address, String phone, String category,
                              String openingHours, Integer slotStepMinutes, String slug) {
        this(name, address, phone, category, openingHours, slotStepMinutes, null, slug);
    }

}
