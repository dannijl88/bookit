package com.dani.bookit.services;

import com.dani.bookit.dto.AppointmentRequestDto;
import com.dani.bookit.dto.AppointmentResponseDto;
import com.dani.bookit.dto.ManualAppointmentRequestDto;
import com.dani.bookit.dto.UpdateStatusDto;
import com.dani.bookit.entities.*;
import com.dani.bookit.events.EmailNotificationEvent;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidAppointmentDateTimeException;
import com.dani.bookit.exceptions.InvalidAppointmentStatusException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.exceptions.ScheduleOverlapException;
import com.dani.bookit.mappers.AppointmentMapper;
import com.dani.bookit.repositories.*;
import com.dani.bookit.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final AppointmentRepository repository;
    private final UserRepository userRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeScheduleRepository employeeScheduleRepository;
    private final TimeOffRepository timeOffRepository;
    private final AvailabilityService availabilityService;
    private final BusinessRepository businessRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    private static final Map<Status, Set<Status>> ALLOWED_TRANSITIONS = Map.of(
            Status.PENDING, EnumSet.of(Status.CONFIRMED, Status.CANCELLED),
            Status.CONFIRMED, EnumSet.of(Status.COMPLETED, Status.CANCELLED),
            Status.COMPLETED, EnumSet.noneOf(Status.class),
            Status.CANCELLED, EnumSet.noneOf(Status.class)
    );

    @Transactional
    @CacheEvict(value = "appointments", allEntries = true)
    public AppointmentResponseDto create(AppointmentRequestDto dto, Long userId){

        if(!dto.getAppointmentDateTime().isAfter(LocalDateTime.now(clock))){
            throw new InvalidAppointmentDateTimeException("APPOINTMENT_DATE_IN_PAST",
                    "Appointment date must be in the future");
        }

        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found with id:" + userId));
        BookingOffer offer = lockAndValidateOffer(dto.getEmployeeId(), dto.getServiceId());

        List<LocalTime> availableSlots = availabilityService.getAvailableSlots(dto.getEmployeeId(), dto.getServiceId(), dto.getAppointmentDateTime().toLocalDate());
        if(!availableSlots.contains(dto.getAppointmentDateTime().toLocalTime())){
            // El hueco no está en la lista: averiguamos si el motivo es un solape,
            // un bloqueo, un turno insuficiente o solo un inicio desalineado con
            // el paso de huecos. Así el cliente recibe un mensaje útil.
            rejectUnavailableSlot(offer.employee(), offer.serviceOffering(), dto.getAppointmentDateTime());
        }

        // Además de estar en la lista de huecos, el intervalo completo debe caber
        // en un turno y no solaparse con citas activas ni bloqueos. El bloqueo
        // pesimista del empleado se tomó arriba, antes de leer este estado, para
        // que dos reservas concurrentes no validen a la vez contra los mismos datos.
        validateRequestedInterval(offer.employee(), offer.serviceOffering(), dto.getAppointmentDateTime());
        Appointment newAppointment = AppointmentMapper.toEntity(
                dto, offer.serviceOffering(), offer.employee(), user);
        newAppointment.setStatus(Status.PENDING);
        repository.save(newAppointment);
        // Si en el futuro la cita es de invitado y no deja email, el helper no
        // publica nada y la creacion termina igualmente.
        publishAppointmentEmail(newAppointment.getContactEmail(), "Cita creada", "Tu cita ha sido creada para el " + dto.getAppointmentDateTime());
        return AppointmentMapper.toDto(newAppointment);

    }

    /**
     * Cita creada manualmente por el propietario. Es siempre de invitado: no se
     * vincula a ninguna cuenta existente por email.
     *
     * A diferencia de la reserva pública, el dueño puede elegir cualquier hora
     * libre múltiplo de 5 minutos (no está limitado al paso de huecos
     * sugeridos), pero el intervalo completo debe caber en un turno y no
     * solaparse con citas activas ni bloqueos. Nace CONFIRMED.
     */
    @Transactional
    @CacheEvict(value = "appointments", allEntries = true)
    public AppointmentResponseDto createManual(Long businessId, ManualAppointmentRequestDto dto, Long userId){

        Business business = businessRepository.findById(businessId).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        String normalizedGuestPhone = PhoneNormalizer.normalizeOrThrow(dto.getGuestPhone());

        LocalDateTime start = dto.getAppointmentDateTime();
        if(!start.isAfter(LocalDateTime.now(clock))){
            throw new InvalidAppointmentDateTimeException("APPOINTMENT_DATE_IN_PAST",
                    "Appointment date must be in the future");
        }
        if(start.getMinute() % 5 != 0 || start.getSecond() != 0 || start.getNano() != 0){
            throw new InvalidAppointmentDateTimeException("APPOINTMENT_TIME_NOT_ALIGNED",
                    "Appointment time must be a multiple of 5 minutes");
        }

        BookingOffer offer = lockAndValidateOffer(dto.getEmployeeId(), dto.getServiceId());
        if(!offer.employee().getBusiness().getId().equals(businessId)){
            throw new ResourceNotFoundException("EMPLOYEE_NOT_FOUND",
                    "Employee not found with id: " + dto.getEmployeeId());
        }

        validateRequestedInterval(offer.employee(), offer.serviceOffering(), start);

        Appointment appointment = new Appointment();
        appointment.setAppointmentDatetime(start);
        appointment.setEmployee(offer.employee());
        appointment.setServiceOffering(offer.serviceOffering());
        appointment.setStatus(Status.CONFIRMED);
        appointment.setGuestName(dto.getGuestName().trim());
        appointment.setGuestPhone(normalizedGuestPhone);
        appointment.setGuestEmail(normalizeEmail(dto.getGuestEmail()));
        AppointmentMapper.snapshotService(appointment, offer.serviceOffering());
        repository.save(appointment);
        // Solo se envia si hay email; publishStatusEmail usa getContactEmail().
        publishStatusEmail(appointment);
        return AppointmentMapper.toOwnerDto(appointment);

    }

    @Transactional
    @CacheEvict(value = "appointments", allEntries = true)
    public AppointmentResponseDto updateStatus(Long appointmentId, UpdateStatusDto dto, Long userId){
        Appointment appointment = repository.findById(appointmentId).orElseThrow(() ->
                new ResourceNotFoundException("Appointment not found with id: " + appointmentId));
        if (!appointment.getEmployee().getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        Status currentStatus = appointment.getStatus();
        if (currentStatus != dto.getStatus()
                && !ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of()).contains(dto.getStatus())) {
            throw new InvalidAppointmentStatusException("INVALID_STATUS_TRANSITION",
                    "Invalid status transition from " + currentStatus + " to " + dto.getStatus());
        }
        appointment.setStatus(dto.getStatus());
        repository.save(appointment);
        publishStatusEmail(appointment);
        return AppointmentMapper.toDto(appointment);

    }

    @Transactional(readOnly = true)
    @Cacheable(value = "appointments", key = "#userId + '-' + #pageable.pageNumber + '-' + #pageable.pageSize")
    public Page<AppointmentResponseDto> findByClient(Long userId, Pageable pageable){
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));
        return repository.findByClient(user, pageable).map(AppointmentMapper::toDto);
    }

    @Transactional
    @CacheEvict(value = "appointments", allEntries = true)
    public AppointmentResponseDto cancel(Long appointmentId, Long userId){
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found with id:" + userId));
        Appointment appointment = repository.findById(appointmentId).orElseThrow(() ->
                new ResourceNotFoundException("Appointment not found with id: " + appointmentId));
        // Una cita de invitado no tiene cliente: el endpoint de cancelacion es
        // solo para clientes registrados, asi que se deniega sin lanzar NPE.
        if(appointment.getClient() == null || !appointment.getClient().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        if(appointment.getStatus() == Status.COMPLETED){
            throw new InvalidAppointmentStatusException("APPOINTMENT_COMPLETED_CANNOT_CANCEL",
                    "Completed appointments cannot be cancelled");
        }
        appointment.setStatus(Status.CANCELLED);
        repository.save(appointment);
        publishAppointmentEmail(appointment.getContactEmail(), "Cita cancelada", "Tu cita con fecha " + appointment.getAppointmentDatetime() + " ha sido cancelada");
        return AppointmentMapper.toDto(appointment);

    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponseDto> findByBusiness(Long businessId, Long userId, Pageable pageable){
        Business business = businessRepository.findById(businessId).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }

        // El propietario si necesita el telefono/email para contactar al cliente
        // o al invitado; el resto de respuestas usan la variante segura.
        return repository.findByEmployee_Business(business, pageable).map(AppointmentMapper::toOwnerDto);
    }

    /**
     * Bloqueo pesimista del empleado + comprobaciones comunes de creación:
     * empleado, servicio y negocio activos, y servicio perteneciente al mismo
     * negocio que el empleado. Se ejecuta antes de leer horarios, citas o
     * bloqueos para que dos creaciones concurrentes no validen a la vez contra
     * el mismo estado.
     */
    private BookingOffer lockAndValidateOffer(Long employeeId, Long serviceId){
        ServiceOffering serviceOffering = serviceOfferingRepository.findById(serviceId).orElseThrow(() ->
                new ResourceNotFoundException("SERVICE_NOT_FOUND", "Service offering not found with id:" + serviceId));
        Employee employee = employeeRepository.findByIdForUpdate(employeeId).orElseThrow(() ->
                new ResourceNotFoundException("EMPLOYEE_NOT_FOUND", "Employee not found with id:" + employeeId));
        if(!Boolean.TRUE.equals(employee.getActive())){
            throw new ResourceNotFoundException("EMPLOYEE_INACTIVE", "Employee is not active with id: " + employeeId);
        }
        if(!Boolean.TRUE.equals(serviceOffering.getActive())){
            throw new ResourceNotFoundException("SERVICE_INACTIVE", "Service offering is not active with id: " + serviceId);
        }
        if(!Boolean.TRUE.equals(employee.getBusiness().getActive())){
            throw new ResourceNotFoundException("BUSINESS_INACTIVE", "Business is not active with id: " + employee.getBusiness().getId());
        }
        if(!serviceOffering.getBusiness().getId().equals(employee.getBusiness().getId())){
            throw new ResourceNotFoundException("SERVICE_BUSINESS_MISMATCH",
                    "The service does not belong to the same business as the employee");
        }
        if(!serviceOfferingRepository.existsServiceEmployee(
                serviceOffering.getId(), employee.getId())){
            throw new ResourceNotFoundException("SERVICE_NOT_OFFERED_BY_EMPLOYEE",
                    "The employee does not offer the requested service");
        }
        return new BookingOffer(employee, serviceOffering);
    }

    private String normalizeEmail(String email){
        return email == null || email.isBlank() ? null : email.trim();
    }

    private record BookingOffer(Employee employee, ServiceOffering serviceOffering) {
    }

    /**
     * Valida el intervalo real de la cita además de la lista de huecos:
     * debe caber completo en un turno, no solaparse con citas activas (con el
     * margen configurado) y no tocar ningún bloqueo. La lista de huecos se
     * sigue comprobando después para exigir que el inicio esté alineado con el
     * paso del negocio.
     */
    private void validateRequestedInterval(Employee employee, ServiceOffering serviceOffering,
                                           LocalDateTime start) {
        LocalDateTime end = start.plusMinutes(serviceOffering.getDuration());
        if (end.toLocalDate().isAfter(start.toLocalDate())) {
            throw new ScheduleOverlapException("APPOINTMENT_OUTSIDE_SCHEDULE",
                    "Appointment time is outside the professional's schedule");
        }

        int marginMinutes = employee.getBusiness().getAppointmentMarginMinutes() != null
                ? employee.getBusiness().getAppointmentMarginMinutes()
                : AvailabilityService.DEFAULT_MARGIN_MINUTES;
        boolean withinSchedule = employeeScheduleRepository
                .findByEmployeeAndDayOfWeek(employee, start.getDayOfWeek())
                .stream()
                .anyMatch(schedule -> {
                    LocalDateTime scheduleStart = start.toLocalDate().atTime(schedule.getStartTime());
                    LocalDateTime scheduleEnd = start.toLocalDate().atTime(schedule.getEndTime());
                    return !start.isBefore(scheduleStart) && !end.isAfter(scheduleEnd);
                });
        if (!withinSchedule) {
            throw new ScheduleOverlapException("APPOINTMENT_OUTSIDE_SCHEDULE",
                    "Appointment time is outside the professional's schedule");
        }

        LocalDateTime startOfDay = start.toLocalDate().atStartOfDay();
        LocalDateTime endOfDay = start.toLocalDate().atTime(LocalTime.MAX);
        LocalDateTime candidateUntil = end.plusMinutes(marginMinutes);
        boolean overlaps = repository
                .findByEmployeeAndAppointmentDatetimeBetween(employee, startOfDay, endOfDay)
                .stream()
                .filter(appointment -> appointment.getStatus() != Status.CANCELLED)
                .anyMatch(appointment -> {
                    LocalDateTime appointmentStart = appointment.getAppointmentDatetime();
                    LocalDateTime appointmentEnd = appointmentStart
                            .plusMinutes(effectiveDuration(appointment))
                            .plusMinutes(marginMinutes);
                    return start.isBefore(appointmentEnd) && appointmentStart.isBefore(candidateUntil);
                });
        if (overlaps) {
            throw new ScheduleOverlapException("APPOINTMENT_SLOT_OCCUPIED",
                    "Slot already occupied by another appointment");
        }

        if (!timeOffRepository
                .findByEmployeeAndStartDatetimeLessThanAndEndDatetimeGreaterThan(employee, end, start)
                .isEmpty()) {
            throw new ScheduleOverlapException("APPOINTMENT_SLOT_BLOCKED", "Slot blocked by the business");
        }
    }

    private int effectiveDuration(Appointment appointment) {
        Integer snapshot = appointment.getServiceDurationMinutes();
        return snapshot != null ? snapshot : appointment.getServiceOffering().getDuration();
    }

    /**
     * Se llama solo cuando el inicio no está en la lista de huecos. Si el
     * intervalo incumple turno, solape o bloqueo, lanza el mensaje concreto;
     * si todo lo anterior es válido, el único motivo posible es que el inicio
     * no coincide con el paso de huecos del negocio. No se escribe nada.
     */
    private void rejectUnavailableSlot(Employee employee, ServiceOffering serviceOffering,
                                       LocalDateTime start) {
        validateRequestedInterval(employee, serviceOffering, start);
        throw new ScheduleOverlapException("APPOINTMENT_SLOT_NOT_ALIGNED",
                "Start time does not match an available slot");
    }

    private void publishAppointmentEmail(String to, String subject, String body){
        // Las citas de invitado pueden no tener email: no se envia nada y la
        // operacion de negocio sigue adelante.
        if (to == null || to.isBlank()) {
            return;
        }
        eventPublisher.publishEvent(new EmailNotificationEvent(to, subject, body));
    }

    private void publishStatusEmail(Appointment appointment){
        Status status = appointment.getStatus();
        String date = appointment.getAppointmentDatetime().toString();
        String subject;
        String body;
        switch (status) {
            case CONFIRMED -> {
                subject = "Cita confirmada";
                body = "Tu cita con fecha " + date + " ha sido confirmada.";
            }
            case CANCELLED -> {
                subject = "Cita cancelada";
                body = "Tu cita con fecha " + date + " ha sido cancelada por el negocio.";
            }
            case COMPLETED -> {
                subject = "Cita completada";
                body = "Tu cita con fecha " + date + " se ha marcado como completada. ¡Gracias!";
            }
            default -> {
                subject = "Estado de la cita actualizado";
                body = "Tu cita con fecha " + date + " tiene un nuevo estado: " + status + ".";
            }
        }
        // Cliente registrado o invitado; si no hay email, el helper no envia nada.
        publishAppointmentEmail(appointment.getContactEmail(), subject, body);
    }

}
