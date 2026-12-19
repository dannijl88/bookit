package com.dani.bookit.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Setter @Getter
@NoArgsConstructor
@AllArgsConstructor
public class ServiceOfferingResponseDto {

    private Long id;
    private String name;
    private String description;
    private Double price;
    private Integer duration;
    private Long businessId;
    private String businessName;
    private Boolean active;
    /** Empleados que ofrecen este servicio (al menos uno en servicios nuevos). */
    private List<Long> employeeIds = new ArrayList<>();

}
