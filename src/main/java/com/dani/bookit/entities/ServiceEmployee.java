package com.dani.bookit.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Asociacion explicita entre un servicio y un empleado que lo ofrece.
 * Un servicio debe tener al menos una asociacion para poder guardarse.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "service_employees",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_service_employees_service_employee",
                columnNames = {"service_id", "employee_id"}))
public class ServiceEmployee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private ServiceOffering serviceOffering;

    @ManyToOne(optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public ServiceEmployee(ServiceOffering serviceOffering, Employee employee) {
        this.serviceOffering = serviceOffering;
        this.employee = employee;
    }
}
