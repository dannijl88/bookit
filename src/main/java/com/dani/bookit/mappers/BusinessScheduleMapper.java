package com.dani.bookit.mappers;

import com.dani.bookit.dto.BusinessScheduleRequestDto;
import com.dani.bookit.dto.BusinessScheduleResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.BusinessSchedule;

import java.util.Comparator;
import java.util.List;

public class BusinessScheduleMapper {

    public static BusinessSchedule toEntity(BusinessScheduleRequestDto dto, Business business) {
        return new BusinessSchedule(null, business, dto.getDayOfWeek(),
                dto.getStartTime(), dto.getEndTime());
    }

    public static BusinessScheduleResponseDto toResponseDto(BusinessSchedule schedule) {
        return new BusinessScheduleResponseDto(
                schedule.getId(),
                schedule.getBusiness().getId(),
                schedule.getDayOfWeek(),
                schedule.getStartTime(),
                schedule.getEndTime());
    }

    public static List<BusinessScheduleResponseDto> toResponseList(List<BusinessSchedule> schedules) {
        return schedules.stream()
                .sorted(Comparator.comparing(BusinessSchedule::getDayOfWeek)
                        .thenComparing(BusinessSchedule::getStartTime))
                .map(BusinessScheduleMapper::toResponseDto)
                .toList();
    }

}
