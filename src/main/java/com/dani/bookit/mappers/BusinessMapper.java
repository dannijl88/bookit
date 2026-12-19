package com.dani.bookit.mappers;

import com.dani.bookit.dto.BusinessRequestDto;
import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.User;

import java.time.ZoneId;

public class BusinessMapper {

    public static final String DEFAULT_TIME_ZONE = "Europe/Madrid";

    public static Business toEntity(BusinessRequestDto dto, User owner){

        Business business = new Business();
        business.setName(dto.getName());
        business.setPhone(dto.getPhone());
        business.setAddress(dto.getAddress());
        business.setCategory(dto.getCategory());
        business.setOpeningHours(dto.getOpeningHours());
        business.setSlotStepMinutes(dto.getSlotStepMinutes());
        business.setAppointmentMarginMinutes(dto.getAppointmentMarginMinutes());
        business.setOwner(owner);
        return business;

    }

    public static BusinessResponseDto toResponseDto(Business business){
        return toResponseDto(business, null);
    }

    /**
     * Incluye la zona horaria con la que el backend calcula "hoy" y la
     * disponibilidad. El frontend la usa para no depender de la zona del
     * navegador (ni de UTC).
     */
    public static BusinessResponseDto toResponseDto(Business business, ZoneId appZoneId){

        BusinessResponseDto dto = new BusinessResponseDto();
        dto.setId(business.getId());
        dto.setName(business.getName());
        dto.setAddress(business.getAddress());
        dto.setCategory(business.getCategory());
        dto.setPhone(business.getPhone());
        dto.setOpeningHours(business.getOpeningHours());
        dto.setSlotStepMinutes(business.getSlotStepMinutes());
        dto.setAppointmentMarginMinutes(business.getAppointmentMarginMinutes());
        dto.setTimeZone(appZoneId != null && appZoneId.getId() != null
                ? appZoneId.getId()
                : DEFAULT_TIME_ZONE);
        dto.setOwnerId(business.getOwner().getId());
        dto.setOwnerName(business.getOwner().getName());
        dto.setActive(business.getActive());
        dto.setSlug(business.getSlug());
        return dto;

    }

}
