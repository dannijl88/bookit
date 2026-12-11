package com.dani.bookit.controllers;

import com.dani.bookit.dto.*;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Review;
import com.dani.bookit.security.CustomUserDetails;
import com.dani.bookit.services.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/businesses")
@RequiredArgsConstructor
@Tag(name = "Businesses", description = "Gestión de negocios")
public class BusinessController {

    private final BusinessService service;
    private final ServiceOfferingService serviceOfferingService;
    private final AppointmentService appointmentService;
    private final ReviewService reviewService;
    private final EmployeeService employeeService;
    private final AgendaService agendaService;

    @PostMapping
    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @Operation(summary = "Crear negocio", description = "Permite a un propietario crear un nuevo negocio")
    @ApiResponse(responseCode = "201", description = "Negocio creado correctamente")
    @ApiResponse(responseCode = "400", description = "Datos inválidos")
    public ResponseEntity<BusinessResponseDto> create(
            @Valid @RequestBody BusinessRequestDto dto, @AuthenticationPrincipal CustomUserDetails userDetails){
        Long ownerId = userDetails.getUser().getId();
        BusinessResponseDto business = service.create(dto, ownerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(business);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @Operation(summary = "Actualizar negocio",
            description = "Actualiza nombre, dirección, teléfono, horario de apertura, categoría y paso de agenda. "
                    + "El slug solo cambia si se envía explícitamente; renombrar no modifica el enlace público.")
    @ApiResponse(responseCode = "200", description = "Negocio actualizado correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    @ApiResponse(responseCode = "403", description = "Acceso denegado")
    public ResponseEntity<BusinessResponseDto> update(
            @Valid @RequestBody BusinessRequestDto dto, @PathVariable Long id, @AuthenticationPrincipal CustomUserDetails userDetails){
        BusinessResponseDto updatedDto = service.update(dto, id, userDetails.getUser().getId());
        return ResponseEntity.ok().body(updatedDto);
    }

    @GetMapping
    @Operation(summary = "Listar negocios por categoría", description = "Obtiene una lista paginada de negocios por categoría")
    @ApiResponse(responseCode = "200", description = "Lista de negocios obtenida correctamente")
    public ResponseEntity<Page<BusinessResponseDto>> getBusinesses(@RequestParam String category, Pageable pageable){
        return ResponseEntity.ok(service.findByCategory(category, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener negocio por id", description = "Obtiene la ficha pública de un negocio activo")
    @ApiResponse(responseCode = "200", description = "Negocio obtenido correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado o desactivado")
    public ResponseEntity<BusinessResponseDto> getBusinessById(@PathVariable Long id){
        return ResponseEntity.ok(service.findById(id));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @Operation(summary = "Mis negocios", description = "Obtiene los negocios del propietario autenticado")
    @ApiResponse(responseCode = "200", description = "Negocios obtenidos correctamente")
    public ResponseEntity<List<BusinessResponseDto>> findMine(@AuthenticationPrincipal CustomUserDetails userDetails){
        return ResponseEntity.ok(service.findByOwner(userDetails.getUser().getId()));
    }

    @GetMapping("/{businessId}/services")
    @Operation(summary = "Obtener servicios del negocio", description = "Lista los servicios ofrecidos por un negocio")
    @ApiResponse(responseCode = "200", description = "Servicios obtenidos correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    public ResponseEntity<List<ServiceOfferingResponseDto>> findByBusiness(@PathVariable Long businessId){
        List<ServiceOfferingResponseDto> services = serviceOfferingService.findByBusiness(businessId);
        return ResponseEntity.ok(services);
    }

    @GetMapping("/{businessId}/appointments")
    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @Operation(summary = "Citas del negocio",
            description = "Obtiene las citas de un negocio para el propietario, incluyendo el telefono y el email de contacto del cliente registrado o del invitado")
    @ApiResponse(responseCode = "200", description = "Citas obtenidas correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    public ResponseEntity<Page<AppointmentResponseDto>> findByEmployee(
            @PathVariable Long businessId, @AuthenticationPrincipal CustomUserDetails userDetails, Pageable pageable){
        Page<AppointmentResponseDto> dto = appointmentService.findByBusiness(businessId, userDetails.getUser().getId(), pageable);
        return ResponseEntity.ok().body(dto);
    }

    @PostMapping("/{businessId}/appointments/manual")
    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @Operation(summary = "Crear cita manual",
            description = "El propietario crea una cita de invitado (sin cuenta) para un empleado y servicio de su negocio. "
                    + "Admite cualquier hora libre múltiplo de 5 minutos dentro de un turno. Nace confirmada y, si hay email, "
                    + "se envía la confirmación.")
    @ApiResponse(responseCode = "201", description = "Cita creada y confirmada")
    @ApiResponse(responseCode = "400", description = "Fecha pasada o hora no múltipla de 5 minutos")
    @ApiResponse(responseCode = "403", description = "El negocio no pertenece al propietario")
    @ApiResponse(responseCode = "404", description = "Negocio, empleado o servicio no encontrado")
    @ApiResponse(responseCode = "409", description = "Hora ocupada, fuera del turno del profesional o bloqueada")
    public ResponseEntity<AppointmentResponseDto> createManualAppointment(
            @PathVariable Long businessId,
            @Valid @RequestBody ManualAppointmentRequestDto dto,
            @AuthenticationPrincipal CustomUserDetails userDetails){
        AppointmentResponseDto created = appointmentService.createManual(
                businessId, dto, userDetails.getUser().getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{businessId}/agenda")
    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @Operation(summary = "Agenda del negocio",
            description = "Devuelve, para un rango maximo de 14 dias, las citas (sin canceladas salvo includeCancelled=true) "
                    + "y los bloqueos de los empleados del negocio, ordenados por hora de inicio. El filtro employeeId "
                    + "limita la agenda a un unico empleado del negocio.")
    @ApiResponse(responseCode = "200", description = "Agenda obtenida correctamente")
    @ApiResponse(responseCode = "400", description = "Rango invalido o superior a 14 dias")
    @ApiResponse(responseCode = "403", description = "El negocio no pertenece al propietario")
    @ApiResponse(responseCode = "404", description = "Negocio o empleado no encontrado")
    public ResponseEntity<AgendaResponseDto> getAgenda(
            @PathVariable Long businessId,
            @RequestParam(name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "employeeId", required = false) Long employeeId,
            @RequestParam(name = "includeCancelled", defaultValue = "false") boolean includeCancelled,
            @AuthenticationPrincipal CustomUserDetails userDetails){
        AgendaResponseDto agenda = agendaService.getAgenda(
                businessId, from, to, employeeId, includeCancelled, userDetails.getUser().getId());
        return ResponseEntity.ok(agenda);
    }

    @GetMapping("/{businessId}/reviews")
    @Operation(summary = "Reseñas del negocio", description = "Obtiene las reseñas de un negocio")
    @ApiResponse(responseCode = "200", description = "Reseñas obtenidas correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    public ResponseEntity<Page<ReviewResponseDto>> getReviewsByBusiness(@PathVariable Long businessId, Pageable pageable){
        Page<ReviewResponseDto> dto = reviewService.getReviewsByBusiness(businessId, pageable);
        return ResponseEntity.ok().body(dto);
    }

    @GetMapping("/{businessId}/employees")
    @Operation(summary = "Empleados del negocio", description = "Obtiene la lista de empleados de un negocio")
    @ApiResponse(responseCode = "200", description = "Empleados obtenidos correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    public ResponseEntity<List<EmployeeResponseDto>> getEmployeeByBusiness(@PathVariable Long businessId){
        List<EmployeeResponseDto> dto = employeeService.findByBusiness(businessId);
        return ResponseEntity.ok().body(dto);
    }

    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @PatchMapping("/{id}/activate")
    @Operation(summary = "Activar negocio", description = "Activa un negocio")
    @ApiResponse(responseCode = "200", description = "Negocio activado correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    @ApiResponse(responseCode = "403", description = "Acceso denegado")
    public ResponseEntity<BusinessResponseDto> activate(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails userDetails){
        BusinessResponseDto dto = service.activate(id, userDetails.getUser().getId());
        return ResponseEntity.ok().body(dto);
    }

    @PreAuthorize("hasRole('BUSINESS_OWNER')")
    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Desactivar negocio", description = "Desactiva un negocio")
    @ApiResponse(responseCode = "200", description = "Negocio desactivado correctamente")
    @ApiResponse(responseCode = "404", description = "Negocio no encontrado")
    @ApiResponse(responseCode = "403", description = "Acceso denegado")
    public ResponseEntity<BusinessResponseDto> deactivate(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails userDetails){
        BusinessResponseDto dto = service.deactivate(id, userDetails.getUser().getId());
        return ResponseEntity.ok().body(dto);
    }

}
