package com.dani.bookit.services;

import com.dani.bookit.dto.BusinessRequestDto;
import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidBusinessSettingsException;
import com.dani.bookit.exceptions.InvalidSlugException;
import com.dani.bookit.exceptions.ResourceAlreadyInUseException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.mappers.BusinessMapper;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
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

    private final BusinessRepository repository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final ZoneId appZoneId;

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto create(BusinessRequestDto dto, Long ownerId){

         User user = userRepository.findById(ownerId).orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + ownerId));

         Business newBusiness = BusinessMapper.toEntity(dto, user);
         applyScheduleSettings(newBusiness, dto, true);
         if (dto.getSlug() != null && !dto.getSlug().isBlank()) {
             newBusiness.setSlug(validateExplicitSlug(dto.getSlug(), null));
         } else {
             newBusiness.setSlug(generateUniqueSlug(dto.getName()));
         }
         repository.save(newBusiness);
         return BusinessMapper.toResponseDto(newBusiness, appZoneId);
     }

    @Transactional(readOnly = true)
     @Cacheable(value = "businesses", key = "#category + '-' + #pageable.pageNumber + '-' + #pageable.pageSize")
     public Page<BusinessResponseDto> findByCategory(String category, Pageable pageable){
         return repository.findActiveByCategoryIgnoringAccents(category, pageable)
                 .map(business -> BusinessMapper.toResponseDto(business, appZoneId));
     }

    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "'owner-' + #ownerId")
    public List<BusinessResponseDto> findByOwner(Long ownerId){
        User owner = userRepository.findById(ownerId).orElseThrow(() ->
                new ResourceNotFoundException("User not found with id: " + ownerId));
        return repository.findByOwner(owner).stream()
                .map(business -> BusinessMapper.toResponseDto(business, appZoneId))
                .toList();
    }

    /**
     * Ficha pública de un negocio. Solo se devuelven negocios activos: uno
     * desactivado deja de ser visible y responde como "no encontrado", igual
     * que el listado por categoría.
     */
    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "'id-' + #id")
    public BusinessResponseDto findById(Long id){
        Business business = repository.findById(id).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + id));
        if(Boolean.FALSE.equals(business.getActive())){
            throw new ResourceNotFoundException("Business not found with id: " + id);
        }
        return BusinessMapper.toResponseDto(business, appZoneId);
    }

    /**
     * Ficha pública por enlace estable. Igual que por id, un negocio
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
        return BusinessMapper.toResponseDto(business, appZoneId);
    }

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto update(BusinessRequestDto dto, Long businessId, Long userId){

        Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        business.setName(dto.getName());
        business.setPhone(dto.getPhone());
        business.setCategory(dto.getCategory());
        business.setOpeningHours(dto.getOpeningHours());
        business.setAddress(dto.getAddress());
        applyScheduleSettings(business, dto, false);
        // Renombrar el negocio no cambia el slug: solo se toca si el dueño lo
        // envía explícitamente. Así los enlaces y QR ya impresos no se rompen.
        if (dto.getSlug() != null && !dto.getSlug().isBlank()) {
            business.setSlug(validateExplicitSlug(dto.getSlug(), businessId));
        }
        repository.save(business);
        return BusinessMapper.toResponseDto(business, appZoneId);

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
         return BusinessMapper.toResponseDto(business, appZoneId);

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
        return BusinessMapper.toResponseDto(business, appZoneId);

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
     * Valida un slug enviado por el dueño. No reutiliza normalizeSlug porque
     * aquí queremos rechazar formatos raros, no corregirlos en silencio.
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

    /** Mismas reglas que la V6: sin tildes/ñ, minúsculas y guiones simples. */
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
