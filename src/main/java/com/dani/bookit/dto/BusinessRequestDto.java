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

    /** NULL = usar la duración del servicio como paso entre huecos. */
    @Min(5)
    @Max(120)
    private Integer slotStepMinutes;

    /**
     * Enlace público. En el alta es opcional (si falta se genera desde el
     * nombre). En la edición, null o vacío significa "no cambiar".
     */
    @Size(max = 80)
    private String slug;

}
