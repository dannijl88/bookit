package com.dani.bookit.services;

import com.dani.bookit.dto.CopyScheduleDayRequestDto;
import com.dani.bookit.dto.EmployeeScheduleRequestDto;
import com.dani.bookit.dto.EmployeeScheduleResponseDto;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.EmployeeSchedule;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.exceptions.ScheduleOperationException;
import com.dani.bookit.exceptions.ScheduleOverlapException;
import com.dani.bookit.exceptions.ScheduleOverwriteRequiredException;
import com.dani.bookit.mappers.EmployeeScheduleMapper;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EmployeeScheduleService {

    private final EmployeeScheduleRepository repository;
    private final EmployeeRepository employeeRepository;

    @Transactional
    public EmployeeScheduleResponseDto create(EmployeeScheduleRequestDto dto, Long employeeId, Long userId){

        Employee employee = employeeRepository.findById(employeeId).orElseThrow(() -> new
                ResourceNotFoundException("Employee not found with id: " + employeeId));

        if(!employee.getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }

        List<EmployeeSchedule> schedules = repository.findByEmployeeAndDayOfWeek(employee, dto.getDayOfWeek());
        boolean overlaps = schedules.stream().anyMatch(schedule ->
                dto.getStartTime().isBefore(schedule.getEndTime()) && schedule.getStartTime().isBefore(dto.getEndTime()));
        if(overlaps){
            throw new ScheduleOverlapException("SCHEDULE_OVERLAP",
                    "This schedule overlaps with existing schedule");
        }

        EmployeeSchedule newSchedule = EmployeeScheduleMapper.toEntity(dto, employee);
        repository.save(newSchedule);

        return EmployeeScheduleMapper.toResponseDto(newSchedule);

    }

    @Transactional(readOnly = true)
    public List<EmployeeScheduleResponseDto> findByEmployee(Long employeeId){
        Employee employee = employeeRepository.findById(employeeId).orElseThrow(() ->
                new ResourceNotFoundException("Employee not found with id: " + employeeId));
        return repository.findByEmployee(employee).stream()
                .map(EmployeeScheduleMapper::toResponseDto)
                .toList();
    }

    /**
     * Copia todos los turnos de `sourceDay` a cada dia de `targetDays` en una
     * sola transaccion: o se aplican todos los dias destino o ninguno. Si
     * algun destino ya tiene turnos exige `overwrite = true`; sin esa
     * confirmacion no borra nada.
     */
    @Transactional
    public List<EmployeeScheduleResponseDto> copyDay(Long employeeId,
                                                     CopyScheduleDayRequestDto dto,
                                                     Long userId){
        Employee employee = employeeRepository.findById(employeeId).orElseThrow(() ->
                new ResourceNotFoundException("Employee not found with id: " + employeeId));
        if (!employee.getBusiness().getOwner().getId().equals(userId)) {
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        if (dto == null || dto.getSourceDay() == null
                || dto.getTargetDays() == null || dto.getTargetDays().isEmpty()) {
            throw new ScheduleOperationException("INVALID_SCHEDULE_COPY",
                    "sourceDay and at least one targetDay are required");
        }

        DayOfWeek sourceDay = dto.getSourceDay();
        Set<DayOfWeek> targetDays = new LinkedHashSet<>();
        for (DayOfWeek target : dto.getTargetDays()) {
            if (target == null || target == sourceDay || !targetDays.add(target)) {
                throw new ScheduleOperationException("INVALID_SCHEDULE_COPY",
                        "targetDays must be distinct days other than sourceDay");
            }
        }

        List<EmployeeSchedule> sourceShifts = repository
                .findByEmployeeAndDayOfWeek(employee, sourceDay);
        if (sourceShifts == null || sourceShifts.isEmpty()) {
            throw new ScheduleOperationException("SOURCE_DAY_EMPTY",
                    "sourceDay has no shifts to copy");
        }
        validateCopiedShifts(sourceShifts);

        List<EmployeeSchedule> existing = repository.findByEmployee(employee);
        List<EmployeeSchedule> existingOnTargets = existing.stream()
                .filter(schedule -> targetDays.contains(schedule.getDayOfWeek()))
                .toList();
        if (!existingOnTargets.isEmpty() && !dto.isOverwrite()) {
            throw new ScheduleOverwriteRequiredException(
                    "Some target days already have shifts; confirm overwrite");
        }

        List<EmployeeSchedule> copies = new ArrayList<>();
        for (DayOfWeek target : targetDays) {
            for (EmployeeSchedule source : sourceShifts) {
                EmployeeSchedule copy = new EmployeeSchedule();
                copy.setEmployee(employee);
                copy.setDayOfWeek(target);
                copy.setStartTime(source.getStartTime());
                copy.setEndTime(source.getEndTime());
                copies.add(copy);
            }
        }

        if (!existingOnTargets.isEmpty()) {
            repository.deleteAll(existingOnTargets);
        }
        repository.saveAll(copies);
        return repository.findByEmployee(employee).stream()
                .sorted(Comparator.comparing(EmployeeSchedule::getDayOfWeek)
                        .thenComparing(EmployeeSchedule::getStartTime))
                .map(EmployeeScheduleMapper::toResponseDto)
                .toList();
    }

    private void validateCopiedShifts(List<EmployeeSchedule> shifts) {
        List<EmployeeSchedule> sorted = shifts.stream()
                .sorted(Comparator.comparing(EmployeeSchedule::getStartTime))
                .toList();
        for (EmployeeSchedule shift : sorted) {
            if (shift.getStartTime() == null || shift.getEndTime() == null
                    || !shift.getEndTime().isAfter(shift.getStartTime())) {
                throw new ScheduleOperationException("INVALID_SCHEDULE_RANGE",
                        "endTime must be after startTime");
            }
        }
        for (int index = 1; index < sorted.size(); index++) {
            if (sorted.get(index).getStartTime()
                    .isBefore(sorted.get(index - 1).getEndTime())) {
                throw new ScheduleOverlapException("SCHEDULE_OVERLAP",
                        "This schedule overlaps with existing schedule");
            }
        }
    }

    @Transactional
    public EmployeeScheduleResponseDto update(Long scheduleId, EmployeeScheduleRequestDto dto, Long userId){
        EmployeeSchedule schedule = repository.findById(scheduleId).orElseThrow(() ->
                new ResourceNotFoundException("Schedule not found with id: " + scheduleId));
        if(!schedule.getEmployee().getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }

        List<EmployeeSchedule> schedules = repository.findByEmployeeAndDayOfWeek(schedule.getEmployee(), dto.getDayOfWeek());
        boolean overlaps = schedules.stream()
                .filter(s -> !s.getId().equals(scheduleId))
                .anyMatch(s -> dto.getStartTime().isBefore(s.getEndTime()) && s.getStartTime().isBefore(dto.getEndTime()));
        if(overlaps){
            throw new ScheduleOverlapException("SCHEDULE_OVERLAP",
                    "This schedule overlaps with existing schedule");
        }

        schedule.setDayOfWeek(dto.getDayOfWeek());
        schedule.setStartTime(dto.getStartTime());
        schedule.setEndTime(dto.getEndTime());
        repository.save(schedule);
        return EmployeeScheduleMapper.toResponseDto(schedule);
    }

    @Transactional
    public void delete(Long scheduleId, Long userId){
        EmployeeSchedule schedule = repository.findById(scheduleId).orElseThrow(() ->
                new ResourceNotFoundException("Schedule not found with id: " + scheduleId));
        if(!schedule.getEmployee().getBusiness().getOwner().getId().equals(userId)){
            throw new AccessDeniedCustomException("ACCESS_DENIED", "You don't have permission");
        }
        repository.delete(schedule);
    }

}
