package com.dani.bookit.repositories;

import com.dani.bookit.entities.ServiceEmployee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ServiceEmployeeRepository extends JpaRepository<ServiceEmployee, Long> {

    List<ServiceEmployee> findByServiceOfferingId(Long serviceOfferingId);

    List<ServiceEmployee> findByServiceOfferingIdIn(Collection<Long> serviceOfferingIds);

    boolean existsByServiceOfferingIdAndEmployeeId(Long serviceOfferingId, Long employeeId);

    @Modifying
    @Query("delete from ServiceEmployee se where se.serviceOffering.id = :serviceId")
    void deleteByServiceOfferingId(@Param("serviceId") Long serviceId);

}
