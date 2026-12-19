package com.dani.bookit.services;

import com.dani.bookit.dto.BusinessRequestDto;
import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.dto.BusinessScheduleRequestDto;
import com.dani.bookit.dto.BusinessScheduleResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.BusinessSchedule;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidBusinessSettingsException;
import com.dani.bookit.exceptions.InvalidSlugException;
import com.dani.bookit.exceptions.ResourceAlreadyInUseException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.mappers.BusinessMapper;
import com.dani.bookit.mappers.BusinessScheduleMapper;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.BusinessScheduleRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.UserRepository;
import com.dani.bookit.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class BusinessService {

    private static final int MAX_SLUG_LENGTH = 80;
    private static final Pattern SLUG_PATTERN =
            Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    private static final Set<String> RESERVED_SLUGS =
            Set.of("api", "admin", "negocio", "panel", "login");
    private static final Set<Integer> ALLOWED_SLOT_STEPS = Set.of(5, 10, 15, 20, 30, 60);
    private static final Set<Integer> ALLOWED_MARGINS = Set.of(0, 5, 10, 15, 30);
    private static final DateTimeFormatter HOUR_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final BusinessRepository repository;
    private final BusinessScheduleRepository businessScheduleRepository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final ZoneId appZoneId;

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto create(BusinessRequestDto dto, Long ownerId){

         User user = userRepository.findById(ownerId).orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + ownerId));

         validateRequiredText(dto);
         String normalizedPhone = PhoneNormalizer.normalizeOrThrow(dto.getPhone());
         Business newBusiness = BusinessMapper.toEntity(dto, user);
         newBusiness.setPhone(normalizedPhone);
         applyScheduleSettings(newBusiness, dto, true);
         if (dto.getSlug() != null && !dto.getSlug().isBlank()) {
             newBusiness.setSlug(validateExplicitSlug(dto.getSlug(), null));
         } else {
             newBusiness.setSlug(generateUniqueSlug(dto.getName()));
         }
         List<BusinessSchedule> shifts = buildValidatedShifts(newBusiness, dto.getShifts());
         if (!shifts.isEmpty() && isBlank(newBusiness.getOpeningHours())) {
             newBusiness.setOpeningHours(summarizeShifts(shifts));
         }
         validateOpeningHoursFallback(newBusiness, shifts);
         repository.save(newBusiness);
         List<BusinessSchedule> savedShifts = shifts.isEmpty()
                 ? List.of()
                 : businessScheduleRepository.saveAll(shifts);
         return toResponse(newBusiness, savedShifts);
     }

    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "#category + '-' + #pageable.pageNumber + '-' + #pageable.pageSize")
    public Page<BusinessResponseDto> findByCategory(String category, Pageable pageable){
        return repository.findActiveByCategoryIgnoringAccents(category, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "'owner-' + #ownerId")
    public List<BusinessResponseDto> findByOwner(Long ownerId){
        User owner = userRepository.findById(ownerId).orElseThrow(() ->
                new ResourceNotFoundException("User not found with id: " + ownerId));
        return repository.findByOwner(owner).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Ficha publica de un negocio. Solo se devuelven negocios activos: uno
     * desactivado deja de ser visible y responde como "no encontrado", igual
     * que el listado por categoria.
     */
    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "'id-' + #id")
    public BusinessResponseDto findById(Long id){
        Business business = repository.findById(id).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + id));
        if(Boolean.FALSE.equals(business.getActive())){
            throw new ResourceNotFoundException("Business not found with id: " + id);
        }
        return toResponse(business);
    }

    /**
     * Ficha publica por enlace estable. Igual que por id, un negocio
     * desactivado responde 404 para no dejar visible su ficha.
     */
    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "'slug-' + #slug")
    public BusinessResponseDto findBySlug(String slug){
        Business business = repository.findBySlug(slug).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with slug: " + slug));
        if(Boolean.FALSE.equals(business.getActive())){
            throw new ResourceNotFoundException("Business not found with slug: " + slug);
        }
        return toResponse(business);
    }

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto update(BusinessRequestDto dto, Long businessId, Long userId){

        Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        validateRequiredText(dto);
        business.setName(dto.getName());
        applyPhone(business, dto.getPhone());
        business.setCategory(dto.getCategory());
        business.setAddress(dto.getAddress());
        if (dto.getOpeningHours() != null) {
            business.setOpeningHours(dto.getOpeningHours());
        }
        applyScheduleSettings(business, dto, false);
        // Renombrar el negocio no cambia el slug: solo se toca si el dueno lo
        // envia explicitamente. Asi los enlaces y QR ya impresos no se rompen.
        if (dto.getSlug() != null && !dto.getSlug().isBlank()) {
            business.setSlug(validateExplicitSlug(dto.getSlug(), businessId));
        }
        List<BusinessSchedule> newShifts = dto.getShifts() == null
                ? null
                : buildValidatedShifts(business, dto.getShifts());
        List<BusinessSchedule> savedShifts;
        if (newShifts != null) {
            if (!newShifts.isEmpty() && isBlank(business.getOpeningHours())) {
                business.setOpeningHours(summarizeShifts(newShifts));
            }
            validateOpeningHoursFallback(business, newShifts);
            repository.save(business);
            List<BusinessSchedule> existing = businessScheduleRepository.findByBusiness(business);
            if (!existing.isEmpty()) {
                businessScheduleRepository.deleteAll(existing);
            }
            savedShifts = newShifts.isEmpty()
                    ? List.of()
                    : businessScheduleRepository.saveAll(newShifts);
        } else {
            savedShifts = businessScheduleRepository.findByBusiness(business);
            validateOpeningHoursFallback(business, savedShifts);
            repository.save(business);
        }
        return toResponse(business, savedShifts);
     }
    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto activate(Long businessId, Long userId){

         Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
         if(!business.getOwner().getId().equals(userId)){
             throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
         }
         business.setActive(true);
         repository.save(business);
         return toResponse(business);
     }

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
    public BusinessResponseDto deactivate(Long businessId, Long userId){

        Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        business.setActive(false);
        List<Employee> employees = employeeRepository.findByBusiness(business);
        employees.forEach(e -> e.setActive(false));
        employeeRepository.saveAll(employees);

        List<ServiceOffering> services = serviceOfferingRepository.findByBusiness(business);
        services.forEach(s -> s.setActive(false));
        serviceOfferingRepository.saveAll(services);
        repository.save(business);
        return toResponse(business);
    }

    /** Aplica y valida el paso de huecos y el margen entre citas. */
    private void applyScheduleSettings(Business business, BusinessRequestDto dto, boolean creating) {
        Integer step = dto.getSlotStepMinutes();
        if (step == null) {
            if (creating) {
                business.setSlotStepMinutes(15);
            }
        } else if (!ALLOWED_SLOT_STEPS.contains(step)) {
            throw new InvalidBusinessSettingsException("INVALID_SLOT_STEP",
                    "slotStepMinutes must be one of 5, 10, 15, 20, 30, 60");
        } else {
            business.setSlotStepMinutes(step);
        }

        Integer margin = dto.getAppointmentMarginMinutes();
        if (margin == null) {
            if (creating) {
                business.setAppointmentMarginMinutes(0);
            }
        } else if (!ALLOWED_MARGINS.contains(margin)) {
            throw new InvalidBusinessSettingsException("INVALID_APPOINTMENT_MARGIN",
                    "appointmentMarginMinutes must be one of 0, 5, 10, 15, 30");
        } else {
            business.setAppointmentMarginMinutes(margin);
        }
    }

    private BusinessResponseDto toResponse(Business business) {
        return toResponse(business, businessScheduleRepository.findByBusiness(business));
    }

    private BusinessResponseDto toResponse(Business business, List<BusinessSchedule> shifts) {
        List<BusinessScheduleResponseDto> dtos = shifts == null
                ? List.of()
                : BusinessScheduleMapper.toResponseList(shifts);
        return BusinessMapper.toResponseDto(business, appZoneId, dtos);
    }

    /**
     * Normaliza y valida el telefono al guardar. Si el propietario no cambia el
     * telefono (por ejemplo al renombrar el negocio o editar el enlace), se
     * conserva el valor guardado tal cual, incluidos telefonos legados.
     */
    private void applyPhone(Business business, String submittedPhone) {
        String existing = business.getPhone();
        if (existing != null && submittedPhone != null
                && submittedPhone.trim().equals(existing.trim())) {
            return;
        }
        business.setPhone(PhoneNormalizer.normalizeOrThrow(submittedPhone));
    }

    private void validateRequiredText(BusinessRequestDto dto) {
        if (isBlank(dto.getName())) {
            throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SETTINGS",
                    "name must not be blank");
        }
        if (isBlank(dto.getAddress())) {
            throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SETTINGS",
                    "address must not be blank");
        }
        if (isBlank(dto.getPhone())) {
            throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SETTINGS",
                    "phone must not be blank");
        }
        if (isBlank(dto.getCategory())) {
            throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SETTINGS",
                    "category must not be blank");
        }
    }

    /**
     * Valida los turnos de apertura y los convierte en entidades. No guarda
     * nada: si un turno falla no se modifica ningun dato del negocio.
     */
    private List<BusinessSchedule> buildValidatedShifts(Business business,
                                                        List<BusinessScheduleRequestDto> shifts) {
        if (shifts == null || shifts.isEmpty()) {
            return List.of();
        }
        List<BusinessSchedule> result = new ArrayList<>();
        for (BusinessScheduleRequestDto shift : shifts) {
            if (shift == null || shift.getDayOfWeek() == null
                    || shift.getStartTime() == null || shift.getEndTime() == null) {
                throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SCHEDULE",
                        "Each business shift needs dayOfWeek, startTime and endTime");
            }
            LocalTime start = shift.getStartTime();
            LocalTime end = shift.getEndTime();
            if (!end.isAfter(start)) {
                throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SCHEDULE",
                        "endTime must be after startTime for every business shift");
            }
            result.add(BusinessScheduleMapper.toEntity(shift, business));
        }
        Map<DayOfWeek, List<BusinessSchedule>> byDay = new EnumMap<>(DayOfWeek.class);
        for (BusinessSchedule shift : result) {
            byDay.computeIfAbsent(shift.getDayOfWeek(), key -> new ArrayList<>()).add(shift);
        }
        for (List<BusinessSchedule> dayShifts : byDay.values()) {
            dayShifts.sort(Comparator.comparing(BusinessSchedule::getStartTime));
            for (int index = 1; index < dayShifts.size(); index++) {
                BusinessSchedule previous = dayShifts.get(index - 1);
                BusinessSchedule current = dayShifts.get(index);
                if (current.getStartTime().isBefore(previous.getEndTime())) {
                    throw new InvalidBusinessSettingsException("INVALID_BUSINESS_SCHEDULE",
                            "Business shifts on the same day must not overlap");
                }
            }
        }
        return result;
    }

    /**
     * Si no hay turnos estructurados, el horario legado en texto es obligatorio
     * para no dejar la ficha publica sin ningun horario visible.
     */
    private void validateOpeningHoursFallback(Business business, List<BusinessSchedule> shifts) {
        if ((shifts == null || shifts.isEmpty()) && isBlank(business.getOpeningHours())) {
            throw new InvalidBusinessSettingsException("INVALID_OPENING_HOURS",
                    "openingHours is required when no structured shifts are provided");
        }
    }

    private String summarizeShifts(List<BusinessSchedule> shifts) {
        Map<DayOfWeek, List<BusinessSchedule>> byDay = new EnumMap<>(DayOfWeek.class);
        for (BusinessSchedule shift : shifts) {
            byDay.computeIfAbsent(shift.getDayOfWeek(), key -> new ArrayList<>()).add(shift);
        }
        List<String> parts = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            List<BusinessSchedule> dayShifts = byDay.get(day);
            if (dayShifts == null || dayShifts.isEmpty()) {
                continue;
            }
            dayShifts.sort(Comparator.comparing(BusinessSchedule::getStartTime));
            List<String> ranges = dayShifts.stream()
                    .map(shift -> HOUR_FORMATTER.format(shift.getStartTime())
                            + "-" + HOUR_FORMATTER.format(shift.getEndTime()))
                    .toList();
            parts.add(dayLabel(day) + " " + String.join(", ", ranges));
        }
        return String.join("; ", parts);
    }

    private String dayLabel(DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "Lun";
            case TUESDAY -> "Mar";
            case WEDNESDAY -> "Mie";
            case THURSDAY -> "Jue";
            case FRIDAY -> "Vie";
            case SATURDAY -> "Sab";
            case SUNDAY -> "Dom";
        };
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String generateUniqueSlug(String name) {
        String base = normalizeSlug(name);
        if (base.isEmpty()) {
            base = "negocio";
        }
        base = truncateSlug(base);

        String candidate = base;
        int suffix = 1;
        if (RESERVED_SLUGS.contains(base)) {
            suffix = 2;
            candidate = appendSuffix(base, suffix);
        }
        while (repository.existsBySlug(candidate)) {
            suffix++;
            candidate = appendSuffix(base, suffix);
        }
        return candidate;
    }

    /**
     * Valida un slug enviado por el dueno. No reutiliza normalizeSlug porque
     * aqui queremos rechazar formatos raros, no corregirlos en silencio.
     */
    private String validateExplicitSlug(String raw, Long currentBusinessId) {
        String slug = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (slug.length() > MAX_SLUG_LENGTH || !SLUG_PATTERN.matcher(slug).matches()) {
            throw new InvalidSlugException("INVALID_SLUG",
                    "Slug must contain only lowercase letters, numbers and single hyphens");
        }
        if (RESERVED_SLUGS.contains(slug)) {
            throw new InvalidSlugException("SLUG_RESERVED", "Slug is reserved: " + slug);
        }
        boolean taken = currentBusinessId == null
                ? repository.existsBySlug(slug)
                : repository.existsBySlugAndIdNot(slug, currentBusinessId);
        if (taken) {
            throw new ResourceAlreadyInUseException("SLUG_IN_USE", "Slug already in use: " + slug);
        }
        return slug;
    }

    /** Mismas reglas que la V6: sin tildes/n, minusculas y guiones simples. */
    private String normalizeSlug(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }

    private String truncateSlug(String base) {
        if (base.length() <= MAX_SLUG_LENGTH) {
            return base;
        }
        return base.substring(0, MAX_SLUG_LENGTH).replaceAll("-+$", "");
    }

    private String appendSuffix(String base, int suffix) {
        String suffixPart = "-" + suffix;
        String head = base;
        if (head.length() + suffixPart.length() > MAX_SLUG_LENGTH) {
            head = base.substring(0, MAX_SLUG_LENGTH - suffixPart.length())
                    .replaceAll("-+$", "");
        }
        return head + suffixPart;
    }

}
