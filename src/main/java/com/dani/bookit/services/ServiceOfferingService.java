package com.dani.bookit.services;

import com.dani.bookit.dto.ServiceOfferingRequestDto;
import com.dani.bookit.dto.ServiceOfferingResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceEmployee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidBusinessSettingsException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.mappers.ServiceOfferingMapper;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.ServiceEmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ServiceOfferingService {

    private final ServiceOfferingRepository repository;
    private final BusinessRepository businessRepository;
    private final EmployeeRepository employeeRepository;
    private final ServiceEmployeeRepository serviceEmployeeRepository;

    @Transactional
    public ServiceOfferingResponseDto create(ServiceOfferingRequestDto dto, Long businessId, Long userId){

        Business business = businessRepository.findById(businessId).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + businessId));
        if(!business.getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        validateDuration(dto.getDuration());
        List<Employee> employees = resolveEmployees(dto.getEmployeeIds(), business, true);
        ServiceOffering newServiceOffering = ServiceOfferingMapper.toEntity(dto, business);
        repository.save(newServiceOffering);
        saveAssociations(newServiceOffering, employees);
        return ServiceOfferingMapper.toServiceResponse(newServiceOffering, idsOf(employees));

    }

    @Transactional(readOnly = true)
    public List<ServiceOfferingResponseDto> findByBusiness(Long businessId){

        Business business = businessRepository.findById(businessId).orElseThrow(() ->
                new ResourceNotFoundException("Business not found with id: " + businessId));
        List<ServiceOffering> services = repository.findByBusinessAndActiveTrue(business);
        if (services.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Long>> employeeIdsByService = new HashMap<>();
        List<Long> serviceIds = services.stream().map(ServiceOffering::getId).toList();
        for (Object[] pair : repository.findServiceEmployeePairs(serviceIds)) {
            Long serviceId = ((Number) pair[0]).longValue();
            Long employeeId = ((Number) pair[1]).longValue();
            employeeIdsByService.computeIfAbsent(serviceId, key -> new ArrayList<>()).add(employeeId);
        }
        return services.stream()
                .map(service -> ServiceOfferingMapper.toServiceResponse(service,
                        employeeIdsByService.getOrDefault(service.getId(), List.of())))
                .toList();

    }

    @Transactional
    public ServiceOfferingResponseDto update(ServiceOfferingRequestDto dto, Long serviceOfferingId, Long userId){

        ServiceOffering serviceOffering = repository.findById(serviceOfferingId).orElseThrow(() ->
                new ResourceNotFoundException("Service not found with id: " + serviceOfferingId));
        if(!serviceOffering.getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        validateDuration(dto.getDuration());
        List<Employee> employees = null;
        if (dto.getEmployeeIds() != null) {
            employees = resolveEmployees(dto.getEmployeeIds(), serviceOffering.getBusiness(), false);
        } else {
            // PATCH historico sin employeeIds: mantener las asociaciones actuales,
            // pero nunca permitir que un servicio quede sin ningun profesional.
            if (serviceEmployeeRepository.findByServiceOfferingId(serviceOfferingId).isEmpty()) {
                throw new InvalidBusinessSettingsException("SERVICE_EMPLOYEES_REQUIRED",
                        "A service must be associated with at least one employee");
            }
        }
        serviceOffering.setName(dto.getName());
        serviceOffering.setDescription(dto.getDescription());
        serviceOffering.setDuration(dto.getDuration());
        serviceOffering.setPrice(dto.getPrice());
        repository.save(serviceOffering);
        if (employees != null) {
            serviceEmployeeRepository.deleteByServiceOfferingId(serviceOfferingId);
            serviceEmployeeRepository.flush();
            saveAssociations(serviceOffering, employees);
        }
        List<Long> employeeIds = employees != null
                ? idsOf(employees)
                : repository.findEmployeeIdsByServiceId(serviceOfferingId);
        return ServiceOfferingMapper.toServiceResponse(serviceOffering, employeeIds);
    }

    /** La duracion se guarda en minutos y siempre en multiplos de 5. */
    private void validateDuration(Integer duration){
        if(duration == null || duration < 5 || duration % 5 != 0){
            throw new InvalidBusinessSettingsException("INVALID_SERVICE_DURATION",
                    "Service duration must be a multiple of 5 minutes and at least 5");
        }
    }

    /**
     * Valida que los empleados existan, pertenezcan al negocio y que haya al
     * menos uno. Si la lista viene null en el alta, se usan todos los empleados
     * del negocio (comportamiento historico: el servicio lo ofrece todo el equipo).
     */
    private List<Employee> resolveEmployees(List<Long> requestedIds, Business business, boolean defaultToAll) {
        List<Long> ids;
        if (requestedIds == null) {
            if (!defaultToAll) {
                throw new InvalidBusinessSettingsException("SERVICE_EMPLOYEES_REQUIRED",
                        "A service must be associated with at least one employee");
            }
            ids = employeeRepository.findByBusiness(business).stream().map(Employee::getId).toList();
        } else {
            Set<Long> unique = new LinkedHashSet<>(requestedIds);
            if (unique.contains(null)) {
                throw new InvalidBusinessSettingsException("SERVICE_EMPLOYEES_REQUIRED",
                        "A service must be associated with at least one employee");
            }
            ids = new ArrayList<>(unique);
        }
        if (ids.isEmpty()) {
            throw new InvalidBusinessSettingsException("SERVICE_EMPLOYEES_REQUIRED",
                    "A service must be associated with at least one employee");
        }
        List<Employee> employees = new ArrayList<>();
        for (Long id : ids) {
            Employee employee = employeeRepository.findById(id).orElseThrow(() ->
                    new ResourceNotFoundException("EMPLOYEE_NOT_FOUND",
                            "Employee not found with id: " + id));
            if (employee.getBusiness() == null || !business.getId().equals(employee.getBusiness().getId())) {
                throw new ResourceNotFoundException("EMPLOYEE_NOT_FOUND",
                        "Employee not found with id: " + id);
            }
            employees.add(employee);
        }
        return employees;
    }

    private void saveAssociations(ServiceOffering service, List<Employee> employees) {
        List<ServiceEmployee> associations = employees.stream()
                .map(employee -> new ServiceEmployee(service, employee))
                .toList();
        serviceEmployeeRepository.saveAll(associations);
    }

    private List<Long> idsOf(List<Employee> employees) {
        return employees.stream().map(Employee::getId).distinct().sorted().toList();
    }

    @Transactional
    public ServiceOfferingResponseDto activate(Long serviceOfferingId, Long userId){
        ServiceOffering serviceOffering = repository.findById(serviceOfferingId).orElseThrow(() ->
                new ResourceNotFoundException("Service not found with id: " + serviceOfferingId));
        if(!serviceOffering.getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        serviceOffering.setActive(true);
        repository.save(serviceOffering);
        return ServiceOfferingMapper.toServiceResponse(serviceOffering,
                repository.findEmployeeIdsByServiceId(serviceOfferingId));
    }

    @Transactional
    public ServiceOfferingResponseDto deactivate(Long serviceOfferingId, Long userId){
        ServiceOffering serviceOffering = repository.findById(serviceOfferingId).orElseThrow(() ->
                new ResourceNotFoundException("Service not found with id: " + serviceOfferingId));
        if(!serviceOffering.getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        serviceOffering.setActive(false);
        repository.save(serviceOffering);
        return ServiceOfferingMapper.toServiceResponse(serviceOffering,
                repository.findEmployeeIdsByServiceId(serviceOfferingId));
    }

}
