package com.dani.bookit.repositories;

import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.BusinessSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BusinessScheduleRepository extends JpaRepository<BusinessSchedule, Long> {

    List<BusinessSchedule> findByBusiness(Business business);

    List<BusinessSchedule> findByBusinessOrderByDayOfWeekAscStartTimeAsc(Business business);

    List<BusinessSchedule> findByBusinessIdOrderByDayOfWeekAscStartTimeAsc(Long businessId);

    void deleteByBusiness(Business business);

}
