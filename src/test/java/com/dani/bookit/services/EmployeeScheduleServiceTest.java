package com.dani.bookit.services;

import com.dani.bookit.dto.CopyScheduleDayRequestDto;
import com.dani.bookit.dto.EmployeeScheduleRequestDto;
import com.dani.bookit.dto.EmployeeScheduleResponseDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.EmployeeSchedule;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.ScheduleOperationException;
import com.dani.bookit.exceptions.ScheduleOverlapException;
import com.dani.bookit.exceptions.ScheduleOverwriteRequiredException;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class EmployeeScheduleServiceTest {

    @Mock
    private EmployeeScheduleRepository repository;
    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private EmployeeScheduleService employeeScheduleService;

    private static final Long OWNER_ID = 1L;

    @Test
    void create_savesSchedule_whenThereIsNoOverlap(){

        Employee employee = employee();
        EmployeeScheduleRequestDto dto = new EmployeeScheduleRequestDto(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(11, 0));

        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY)).thenReturn(List.of());

        EmployeeScheduleResponseDto result = employeeScheduleService.create(dto, 2L, OWNER_ID);

        assertThat(result.getStartTime()).isEqualTo(LocalTime.of(9, 0));
        verify(repository).save(any(EmployeeSchedule.class));

    }

    @Test
    void create_throws_whenScheduleOverlapsExistingOne(){

        Employee employee = employee();
        EmployeeSchedule existing = schedule(5L, LocalTime.of(10, 0), LocalTime.of(12, 0));
        EmployeeScheduleRequestDto dto = new EmployeeScheduleRequestDto(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(11, 0));

        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY)).thenReturn(List.of(existing));

        assertThatThrownBy(() -> employeeScheduleService.create(dto, 2L, OWNER_ID))
                .isInstanceOf(ScheduleOverlapException.class);

        verify(repository, never()).save(any());

    }

    @Test
    void create_throws_whenUserIsNotTheOwner(){

        Employee employee = employee();
        EmployeeScheduleRequestDto dto = new EmployeeScheduleRequestDto(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(11, 0));

        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> employeeScheduleService.create(dto, 2L, 999L))
                .isInstanceOf(AccessDeniedCustomException.class);

    }

    @Test
    void update_saves_whenOverlapIsItsOwnSchedule(){

        EmployeeSchedule schedule = schedule(5L, LocalTime.of(9, 0), LocalTime.of(11, 0));
        EmployeeScheduleRequestDto dto = new EmployeeScheduleRequestDto(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(13, 0));

        when(repository.findById(5L)).thenReturn(Optional.of(schedule));
        when(repository.findByEmployeeAndDayOfWeek(schedule.getEmployee(), DayOfWeek.MONDAY)).thenReturn(List.of(schedule));

        EmployeeScheduleResponseDto result = employeeScheduleService.update(5L, dto, OWNER_ID);

        assertThat(result.getEndTime()).isEqualTo(LocalTime.of(13, 0));
        verify(repository).save(schedule);

    }

    @Test
    void update_throws_whenOverlapsAnotherSchedule(){

        EmployeeSchedule schedule = schedule(5L, LocalTime.of(9, 0), LocalTime.of(11, 0));
        EmployeeSchedule other = schedule(6L, LocalTime.of(12, 0), LocalTime.of(14, 0));
        EmployeeScheduleRequestDto dto = new EmployeeScheduleRequestDto(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(13, 0));

        when(repository.findById(5L)).thenReturn(Optional.of(schedule));
        when(repository.findByEmployeeAndDayOfWeek(schedule.getEmployee(), DayOfWeek.MONDAY)).thenReturn(List.of(schedule, other));

        assertThatThrownBy(() -> employeeScheduleService.update(5L, dto, OWNER_ID))
                .isInstanceOf(ScheduleOverlapException.class);

        verify(repository, never()).save(any());

    }

    @Test
    void copyDay_copiesAllSourceShiftsToEveryTargetWithoutTouchingOtherDays() {
        Employee employee = employee();
        EmployeeSchedule mondayMorning = schedule(5L, DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(14, 0));
        EmployeeSchedule mondayAfternoon = schedule(6L, DayOfWeek.MONDAY,
                LocalTime.of(16, 0), LocalTime.of(20, 30));
        List<EmployeeSchedule> stored = new ArrayList<>(List.of(mondayMorning, mondayAfternoon));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY))
                .thenReturn(List.of(mondayMorning, mondayAfternoon));
        when(repository.findByEmployee(employee)).thenReturn(stored);
        when(repository.saveAll(anyList())).thenAnswer(invocation -> {
            List<EmployeeSchedule> saved = invocation.getArgument(0);
            stored.addAll(saved);
            return saved;
        });

        List<EmployeeScheduleResponseDto> result = employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY), false),
                OWNER_ID);

        verify(repository, never()).deleteAll(anyList());
        ArgumentCaptor<List<EmployeeSchedule>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        List<EmployeeSchedule> copies = captor.getValue();
        assertThat(copies).hasSize(4);
        assertThat(copies).extracting(EmployeeSchedule::getDayOfWeek)
                .containsExactly(DayOfWeek.TUESDAY, DayOfWeek.TUESDAY,
                        DayOfWeek.WEDNESDAY, DayOfWeek.WEDNESDAY);
        assertThat(copies).allMatch(copy -> copy.getEmployee() == employee);
        assertThat(copies).extracting(EmployeeSchedule::getStartTime)
                .containsExactly(LocalTime.of(9, 0), LocalTime.of(16, 0),
                        LocalTime.of(9, 0), LocalTime.of(16, 0));
        assertThat(result).hasSize(6);
        assertThat(result).extracting(EmployeeScheduleResponseDto::getDayOfWeek)
                .contains(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY);
    }

    @Test
    void copyDay_refusesToOverwriteExistingTargetDaysWithoutConfirmation() {
        Employee employee = employee();
        EmployeeSchedule monday = schedule(5L, DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(14, 0));
        EmployeeSchedule tuesday = schedule(6L, DayOfWeek.TUESDAY,
                LocalTime.of(10, 0), LocalTime.of(12, 0));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY))
                .thenReturn(List.of(monday));
        when(repository.findByEmployee(employee)).thenReturn(List.of(monday, tuesday));

        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.WEDNESDAY, DayOfWeek.TUESDAY), false),
                OWNER_ID))
                .isInstanceOf(ScheduleOverwriteRequiredException.class)
                .hasFieldOrPropertyWithValue("code", "SCHEDULE_OVERWRITE_REQUIRED");

        verify(repository, never()).deleteAll(anyList());
        verify(repository, never()).saveAll(anyList());
    }

    @Test
    void copyDay_withOverwrite_replacesOnlySelectedTargetDays() {
        Employee employee = employee();
        EmployeeSchedule monday = schedule(5L, DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(14, 0));
        EmployeeSchedule tuesday = schedule(6L, DayOfWeek.TUESDAY,
                LocalTime.of(10, 0), LocalTime.of(12, 0));
        EmployeeSchedule friday = schedule(7L, DayOfWeek.FRIDAY,
                LocalTime.of(15, 0), LocalTime.of(18, 0));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY))
                .thenReturn(List.of(monday));
        when(repository.findByEmployee(employee))
                .thenReturn(List.of(monday, tuesday, friday));
        when(repository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY), true),
                OWNER_ID);

        ArgumentCaptor<List<EmployeeSchedule>> deleted = ArgumentCaptor.forClass(List.class);
        verify(repository).deleteAll(deleted.capture());
        assertThat(deleted.getValue()).containsExactly(tuesday);
        ArgumentCaptor<List<EmployeeSchedule>> saved = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(2);
        assertThat(saved.getValue()).extracting(EmployeeSchedule::getDayOfWeek)
                .containsExactly(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY);
    }

    @Test
    void copyDay_rejectsInvalidTargetsEmptySourceAndForeignOwnerWithoutChanges() {
        Employee employee = employee();
        EmployeeSchedule monday = schedule(5L, DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(14, 0));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));

        // El dia origen no puede ser destino, ni repetirse destinos.
        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.MONDAY), false),
                OWNER_ID))
                .isInstanceOf(ScheduleOperationException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SCHEDULE_COPY");
        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.TUESDAY, DayOfWeek.TUESDAY), false),
                OWNER_ID))
                .isInstanceOf(ScheduleOperationException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SCHEDULE_COPY");
        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY, List.of(), false),
                OWNER_ID))
                .isInstanceOf(ScheduleOperationException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SCHEDULE_COPY");

        // Sin turnos en el dia origen.
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY))
                .thenReturn(List.of());
        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.TUESDAY), true),
                OWNER_ID))
                .isInstanceOf(ScheduleOperationException.class)
                .hasFieldOrPropertyWithValue("code", "SOURCE_DAY_EMPTY");

        // Propietario de otro negocio.
        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.TUESDAY), true),
                999L))
                .isInstanceOf(AccessDeniedCustomException.class);

        verify(repository, never()).deleteAll(anyList());
        verify(repository, never()).saveAll(anyList());
        assertThat(monday.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
    }

    @Test
    void copyDay_rejectsSourceShiftsWithInvalidRange() {
        Employee employee = employee();
        EmployeeSchedule inverted = schedule(5L, DayOfWeek.MONDAY,
                LocalTime.of(14, 0), LocalTime.of(9, 0));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(employee));
        when(repository.findByEmployeeAndDayOfWeek(employee, DayOfWeek.MONDAY))
                .thenReturn(List.of(inverted));

        assertThatThrownBy(() -> employeeScheduleService.copyDay(2L,
                new CopyScheduleDayRequestDto(DayOfWeek.MONDAY,
                        List.of(DayOfWeek.TUESDAY), true),
                OWNER_ID))
                .isInstanceOf(ScheduleOperationException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SCHEDULE_RANGE");

        verify(repository, never()).deleteAll(anyList());
        verify(repository, never()).saveAll(anyList());
    }

    private Employee employee(){
        User owner = new User();
        owner.setId(OWNER_ID);
        owner.setName("Owner");
        Business business = new Business();
        business.setId(1L);
        business.setOwner(owner);
        Employee employee = new Employee();
        employee.setId(2L);
        employee.setName("Ana");
        employee.setBusiness(business);
        return employee;
    }

    private EmployeeSchedule schedule(Long id, LocalTime start, LocalTime end){
        return schedule(id, DayOfWeek.MONDAY, start, end);
    }

    private EmployeeSchedule schedule(Long id, DayOfWeek day, LocalTime start, LocalTime end){
        EmployeeSchedule schedule = new EmployeeSchedule();
        schedule.setId(id);
        schedule.setDayOfWeek(day);
        schedule.setStartTime(start);
        schedule.setEndTime(end);
        schedule.setEmployee(employee());
        return schedule;
    }

}
