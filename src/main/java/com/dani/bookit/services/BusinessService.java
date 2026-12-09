package com.dani.bookit.services;

import com.dani.bookit.dto.BusinessRequestDto;
import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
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

import java.util.List;

@Service
@RequiredArgsConstructor
public class BusinessService {

    private final BusinessRepository repository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto create(BusinessRequestDto dto, Long ownerId){

         User user = userRepository.findById(ownerId).orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + ownerId));

         Business newBusiness = BusinessMapper.toEntity(dto, user);
         repository.save(newBusiness);
         return BusinessMapper.toResponseDto(newBusiness);
     }

    @Transactional(readOnly = true)
     @Cacheable(value = "businesses", key = "#category + '-' + #pageable.pageNumber + '-' + #pageable.pageSize")
     public Page<BusinessResponseDto> findByCategory(String category, Pageable pageable){
         return repository.findActiveByCategoryIgnoringAccents(category, pageable).map(BusinessMapper::toResponseDto);
     }

    @Transactional(readOnly = true)
    @Cacheable(value = "businesses", key = "'owner-' + #ownerId")
    public List<BusinessResponseDto> findByOwner(Long ownerId){
        User owner = userRepository.findById(ownerId).orElseThrow(() ->
                new ResourceNotFoundException("User not found with id: " + ownerId));
        return repository.findByOwner(owner).stream().map(BusinessMapper::toResponseDto).toList();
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
        return BusinessMapper.toResponseDto(business);
    }

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto update(BusinessRequestDto dto, Long businessId, Long userId){

        Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("You don't have permission");
        }
        business.setName(dto.getName());
        business.setPhone(dto.getPhone());
        business.setCategory(dto.getCategory());
        business.setOpeningHours(dto.getOpeningHours());
        business.setAddress(dto.getAddress());
        business.setSlotStepMinutes(dto.getSlotStepMinutes());
        repository.save(business);
        return BusinessMapper.toResponseDto(business);

     }
    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
     public BusinessResponseDto activate(Long businessId, Long userId){

         Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
         if(!business.getOwner().getId().equals(userId)){
             throw new AccessDeniedCustomException("You don't have permission");
         }
         business.setActive(true);
         repository.save(business);
         return BusinessMapper.toResponseDto(business);

     }

    @Transactional
    @CacheEvict(value = "businesses", allEntries = true)
    public BusinessResponseDto deactivate(Long businessId, Long userId){

        Business business = repository.findById(businessId).orElseThrow(() -> new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("You don't have permission");
        }
        business.setActive(false);
        List<Employee> employees = employeeRepository.findByBusiness(business);
        employees.forEach(e -> e.setActive(false));
        employeeRepository.saveAll(employees);

        List<ServiceOffering> services = serviceOfferingRepository.findByBusiness(business);
        services.forEach(s -> s.setActive(false));
        serviceOfferingRepository.saveAll(services);
        repository.save(business);
        return BusinessMapper.toResponseDto(business);

    }

}
