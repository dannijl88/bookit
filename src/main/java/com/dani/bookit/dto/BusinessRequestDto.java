package com.dani.bookit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter @Setter
@NoArgsConstructor
public class BusinessRequestDto {

    private String name;

    private String address;

    private String phone;

    private String category;

    /**
     * Horario legado en texto libre. Se sigue usando como respaldo cuando el
     * negocio no tiene turnos estructurados (`shifts` vacio o nulo).
     */
    private String openingHours;

    /** Opciones permitidas: 5, 10, 15, 20, 30 o 60 minutos. */
    @Min(5)
    @Max(120)
    private Integer slotStepMinutes;

    /** Minutos extra tras cada cita antes de que empiece la siguiente. */
    private Integer appointmentMarginMinutes;

    /**
     * Enlace publico. En el alta es opcional (si falta se genera desde el
     * nombre). En la edicion, null o vacio significa "no cambiar".
     */
    @Size(max = 80)
    private String slug;

    /**
     * Turnos semanales de apertura (solo muestra). Null en una edicion conserva
     * los turnos actuales; una lista vacia los borra y vuelve al texto legado.
     */
    @Size(max = 28)
    private List<@Valid BusinessScheduleRequestDto> shifts;

    /** Constructor historico (sin turnos) para pruebas y llamadas existentes. */
    public BusinessRequestDto(String name, String address, String phone, String category,
                              String openingHours, Integer slotStepMinutes, String slug) {
        this(name, address, phone, category, openingHours, slotStepMinutes, null, slug, null);
    }

    /** Constructor historico (sin turnos) con margen. */
    public BusinessRequestDto(String name, String address, String phone, String category,
                              String openingHours, Integer slotStepMinutes,
                              Integer appointmentMarginMinutes, String slug) {
        this(name, address, phone, category, openingHours, slotStepMinutes,
                appointmentMarginMinutes, slug, null);
    }

    public BusinessRequestDto(String name, String address, String phone, String category,
                              String openingHours, Integer slotStepMinutes,
                              Integer appointmentMarginMinutes, String slug,
                              List<BusinessScheduleRequestDto> shifts) {
        this.name = name;
        this.address = address;
        this.phone = phone;
        this.category = category;
        this.openingHours = openingHours;
        this.slotStepMinutes = slotStepMinutes;
        this.appointmentMarginMinutes = appointmentMarginMinutes;
        this.slug = slug;
        this.shifts = shifts;
    }

}
