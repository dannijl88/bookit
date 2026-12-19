package com.dani.bookit.repositories;

import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.ServiceOffering;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ServiceOfferingRepository extends JpaRepository<ServiceOffering, Long> {

    List<ServiceOffering> findByBusiness(Business business);
    List<ServiceOffering> findByBusinessAndActiveTrue(Business business);

    @Query(value = """
            select exists(
                select 1 from service_employees se
                where se.service_id = :serviceId and se.employee_id = :employeeId
            )
            """, nativeQuery = true)
    boolean existsServiceEmployee(@Param("serviceId") Long serviceId,
                                  @Param("employeeId") Long employeeId);

    @Query(value = "select employee_id from service_employees where service_id = :serviceId order by employee_id",
            nativeQuery = true)
    List<Long> findEmployeeIdsByServiceId(@Param("serviceId") Long serviceId);

    @Query(value = """
            select service_id, employee_id from service_employees
            where service_id in (:serviceIds)
            order by service_id, employee_id
            """, nativeQuery = true)
    List<Object[]> findServiceEmployeePairs(@Param("serviceIds") Collection<Long> serviceIds);

}
