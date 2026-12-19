package com.dani.bookit.entities;

import com.dani.bookit.util.PhoneNormalizer;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Getter @Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "appointments",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_employee_active_slot",
                columnNames = {"employee_id", "active_slot"}))
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    private LocalDateTime appointmentDatetime;

    @Column(name = "active_slot", insertable = false, updatable = false,
            columnDefinition = "timestamp GENERATED ALWAYS AS (CASE WHEN status <> 'CANCELLED' THEN appointment_datetime ELSE NULL END) STORED")
    private LocalDateTime activeSlot;

    @Enumerated(EnumType.STRING)
    private Status status;

    @ManyToOne
    @JoinColumn(name = "client_id")
    private User client;

    @ManyToOne
    @JoinColumn(name = "service_id")
    private ServiceOffering serviceOffering;

    @ManyToOne
    @JoinColumn(name = "employee_id")
    private Employee employee;

    /**
     * Datos de una cita de invitado. Son nulos cuando la cita pertenece a un
     * cliente registrado. El check de V7 exige cliente o (nombre + telefono).
     */
    @Column(name = "guest_name")
    private String guestName;

    @Column(name = "guest_phone")
    private String guestPhone;

    @Column(name = "guest_email")
    private String guestEmail;

    /** Momento en el que el invitado acepto la politica de privacidad. */
    @Column(name = "privacy_consent_at")
    private LocalDateTime privacyConsentAt;

    /**
     * Instantanea del servicio en el momento de reservar. Las citas antiguas
     * pueden tener estos campos nulos: en ese caso se usa el servicio vivo.
     */
    @Column(name = "service_name")
    private String serviceName;

    @Column(name = "service_duration_minutes")
    private Integer serviceDurationMinutes;

    @Column(name = "service_price")
    private Double servicePrice;

    /** Constructor historico (sin instantanea) para pruebas y seeders. */
    public Appointment(Long id, LocalDateTime appointmentDatetime, LocalDateTime activeSlot,
                       Status status, User client, ServiceOffering serviceOffering,
                       Employee employee, String guestName, String guestPhone,
                       String guestEmail, LocalDateTime privacyConsentAt) {
        this(id, appointmentDatetime, activeSlot, status, client, serviceOffering, employee,
                guestName, guestPhone, guestEmail, privacyConsentAt, null, null, null);
    }

    /** El telefono del invitado se guarda siempre normalizado en formato internacional. */
    public void setGuestPhone(String guestPhone) {
        this.guestPhone = PhoneNormalizer.normalize(guestPhone);
    }

    /** Nombre unico de contacto: cliente registrado o invitado. */
    public String getContactName() {
        return client != null ? client.getName() : guestName;
    }

    /** Email de contacto: cliente registrado o invitado (puede ser null). */
    public String getContactEmail() {
        return client != null ? client.getEmail() : guestEmail;
    }

    /** Telefono de contacto: cliente registrado o invitado. */
    public String getContactPhone() {
        return client != null ? client.getPhone() : guestPhone;
    }

}
