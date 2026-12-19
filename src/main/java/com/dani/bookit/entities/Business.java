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

    @Column(name = "slot_step_minutes", nullable = false)
    private Integer slotStepMinutes = 15;

    @Column(name = "appointment_margin_minutes", nullable = false)
    private Integer appointmentMarginMinutes = 0;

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

    /** Constructor histórico (sin margen) para no romper llamadas existentes. */
    public Business(Long id, String name, String address, String phone, String category,
                    String openingHours, Integer slotStepMinutes, Boolean active, User owner,
                    String slug) {
        this(id, name, address, phone, category, openingHours, slotStepMinutes, 0, active, owner, slug);
    }

}
