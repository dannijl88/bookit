package com.dani.bookit.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter
@AllArgsConstructor
@NoArgsConstructor
public class ServiceOfferingRequestDto {

    @NotBlank
    private String name;

    @NotBlank
    private String description;

    @NotNull
    @DecimalMin("0.1")
    private Double price;

    @NotNull
    @Min(5)
    private Integer duration;

    @AssertTrue(message = "duration must be a multiple of 5 minutes")
    public boolean isDurationMultipleOfFive(){
        return duration == null || duration % 5 == 0;
    }

}
