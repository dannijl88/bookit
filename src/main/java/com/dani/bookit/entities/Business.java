package com.dani.bookit.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "business")
public class Business {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String name;

    @NotBlank
    private String address;

    @NotBlank
    private String phone;

    @NotBlank
    private String category;

    @NotBlank
    @Column(name = "opening_hours")
    private String openingHours;

    @Column(name = "slot_step_minutes")
    private Integer slotStepMinutes;

    @NotNull
    private Boolean active = true;

    @ManyToOne
    @JoinColumn(name = "owner_id")
    private User owner;

    /**
     * Enlace público estable. No se regenera al renombrar el negocio; solo
     * cambia cuando el propietario lo edita explícitamente.
     */
    @Column(nullable = false, unique = true, length = 80)
    private String slug;

}
