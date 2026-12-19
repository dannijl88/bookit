package com.dani.bookit.services;

import com.dani.bookit.dto.BusinessRequestDto;
import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.dto.BusinessScheduleRequestDto;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.BusinessSchedule;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.AccessDeniedCustomException;
import com.dani.bookit.exceptions.InvalidBusinessSettingsException;
import com.dani.bookit.exceptions.InvalidPhoneException;
import com.dani.bookit.exceptions.InvalidSlugException;
import com.dani.bookit.exceptions.ResourceAlreadyInUseException;
import com.dani.bookit.exceptions.ResourceNotFoundException;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.BusinessScheduleRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class BusinessServiceTest {

    @Mock
    private BusinessRepository repository;
    @Mock
    private BusinessScheduleRepository businessScheduleRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EmployeeRepository employeeRepository;
    @Mock
    private ServiceOfferingRepository serviceOfferingRepository;

    private BusinessService businessService;

    @BeforeEach
    void setUp() {
        businessService = new BusinessService(repository, businessScheduleRepository,
                userRepository, employeeRepository, serviceOfferingRepository,
                ZoneId.of("Europe/Madrid"));
    }

    @Test
    void findById_exposesConfiguredBusinessTimeZone(){
        Business business = business(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessResponseDto result = businessService.findById(1L);

        assertThat(result.getTimeZone()).isEqualTo("Europe/Madrid");
    }

    @Test
    void findByOwner_exposesConfiguredBusinessTimeZone(){
        Business business = business(1L);
        User owner = business.getOwner();
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(repository.findByOwner(owner)).thenReturn(List.of(business));

        List<BusinessResponseDto> result = businessService.findByOwner(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTimeZone()).isEqualTo("Europe/Madrid");
    }

    @Test
    void deactivate_deactivatesBusinessEmployeesAndServices(){

        Business business = business(1L);
        Employee employee = employee(2L, business);
        ServiceOffering serviceOffering = serviceOffering(3L, business);

        when(repository.findById(1L)).thenReturn(Optional.of(business));
        when(employeeRepository.findByBusiness(business)).thenReturn(List.of(employee));
        when(serviceOfferingRepository.findByBusiness(business)).thenReturn(List.of(serviceOffering));

        BusinessResponseDto result = businessService.deactivate(1L, 1L);

        assertThat(result.getActive()).isFalse();
        assertThat(employee.getActive()).isFalse();
        assertThat(serviceOffering.getActive()).isFalse();
        verify(employeeRepository).saveAll(List.of(employee));
        verify(serviceOfferingRepository).saveAll(List.of(serviceOffering));
        verify(repository).save(business);
    }

    @Test
    void deactivate_throws_whenUserIsNotTheOwner(){

        Business business = business(1L);

        when(repository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> businessService.deactivate(1L, 999L))
                .isInstanceOf(AccessDeniedCustomException.class);

        verify(repository, never()).save(business);
        verify(employeeRepository, never()).findByBusiness(business);
    }

    @Test
    void findById_returnsBusiness_whenItIsActive(){

        Business business = business(1L);

        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessResponseDto result = businessService.findById(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getName()).isEqualTo("Business 1");
        assertThat(result.getActive()).isTrue();
    }

    @Test
    void findById_throws_whenBusinessDoesNotExist(){

        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findById_throws_whenBusinessIsInactive(){

        Business business = business(1L);
        business.setActive(false);

        when(repository.findById(1L)).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> businessService.findById(1L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void create_generatesSlugFromBusinessName(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug("peluqueria-nandu")).thenReturn(false);

        BusinessResponseDto result = businessService.create(request("Peluquería Ñandú", null), 1L);

        assertThat(result.getSlug()).isEqualTo("peluqueria-nandu");
        ArgumentCaptor<Business> captor = ArgumentCaptor.forClass(Business.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSlug()).isEqualTo("peluqueria-nandu");
    }

    @Test
    void create_addsSuffix_whenGeneratedSlugIsAlreadyTaken(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug("peluqueria-nandu")).thenReturn(true);
        when(repository.existsBySlug("peluqueria-nandu-2")).thenReturn(false);

        BusinessResponseDto result = businessService.create(request("Peluquería Ñandú", null), 1L);

        assertThat(result.getSlug()).isEqualTo("peluqueria-nandu-2");
    }

    @Test
    void create_addsSuffix_whenGeneratedSlugIsReserved(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug("api-2")).thenReturn(false);

        BusinessResponseDto result = businessService.create(request("API", null), 1L);

        assertThat(result.getSlug()).isEqualTo("api-2");
    }

    @Test
    void create_truncatesGeneratedSlugToEightyCharacters(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug(anyString())).thenReturn(false);

        BusinessResponseDto result = businessService.create(request("a".repeat(100), null), 1L);

        assertThat(result.getSlug()).hasSize(80);
    }

    @Test
    void create_usesExplicitSlug_whenProvided(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug("mi-local")).thenReturn(false);

        BusinessResponseDto result = businessService.create(request("Otro nombre", "Mi-Local"), 1L);

        assertThat(result.getSlug()).isEqualTo("mi-local");
    }

    @Test
    void create_rejectsExplicitSlugWithInvalidFormat(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));

        assertThatThrownBy(() -> businessService.create(request("Negocio", "mi local"), 1L))
                .isInstanceOf(InvalidSlugException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsReservedExplicitSlug(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));

        assertThatThrownBy(() -> businessService.create(request("Negocio", "admin"), 1L))
                .isInstanceOf(InvalidSlugException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsExplicitSlugAlreadyInUse(){

        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug("mi-local")).thenReturn(true);

        assertThatThrownBy(() -> businessService.create(request("Negocio", "mi-local"), 1L))
                .isInstanceOf(ResourceAlreadyInUseException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void update_keepsSlug_whenNameChangesAndSlugIsNull(){

        Business business = business(1L);
        business.setSlug("enlace-original");
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessResponseDto result = businessService.update(request("Nuevo nombre", null), 1L, 1L);

        assertThat(result.getSlug()).isEqualTo("enlace-original");
        verify(repository, never()).existsBySlug(anyString());
        verify(repository, never()).existsBySlugAndIdNot(anyString(), any());
    }

    @Test
    void update_keepsSlug_whenNameChangesAndSlugIsBlank(){

        Business business = business(1L);
        business.setSlug("enlace-original");
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessResponseDto result = businessService.update(request("Nuevo nombre", "   "), 1L, 1L);

        assertThat(result.getSlug()).isEqualTo("enlace-original");
        verify(repository, never()).existsBySlugAndIdNot(anyString(), any());
    }

    @Test
    void update_changesSlug_whenExplicitSlugIsProvided(){

        Business business = business(1L);
        business.setSlug("enlace-original");
        when(repository.findById(1L)).thenReturn(Optional.of(business));
        when(repository.existsBySlugAndIdNot("nuevo-enlace", 1L)).thenReturn(false);

        BusinessResponseDto result =
                businessService.update(request("Mismo nombre", "nuevo-enlace"), 1L, 1L);

        assertThat(result.getSlug()).isEqualTo("nuevo-enlace");
        verify(repository).save(business);
    }

    @Test
    void update_rejectsExplicitSlugAlreadyInUse(){

        Business business = business(1L);
        business.setSlug("enlace-original");
        when(repository.findById(1L)).thenReturn(Optional.of(business));
        when(repository.existsBySlugAndIdNot("nuevo-enlace", 1L)).thenReturn(true);

        assertThatThrownBy(() ->
                businessService.update(request("Mismo nombre", "nuevo-enlace"), 1L, 1L))
                .isInstanceOf(ResourceAlreadyInUseException.class);

        verify(repository, never()).save(business);
    }

    @Test
    void update_savesEditableFields_andKeepsScheduleSettingsWhenOmitted(){

        Business business = business(1L);
        business.setSlug("enlace-original");
        business.setSlotStepMinutes(30);
        business.setAppointmentMarginMinutes(10);
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Nuevo nombre", "Calle Nueva 3", "910111222", "Peluquería",
                "10:00-19:00", null, null, null);

        BusinessResponseDto result = businessService.update(dto, 1L, 1L);

        assertThat(result.getName()).isEqualTo("Nuevo nombre");
        assertThat(result.getAddress()).isEqualTo("Calle Nueva 3");
        assertThat(result.getPhone()).isEqualTo("+34910111222");
        assertThat(result.getOpeningHours()).isEqualTo("10:00-19:00");
        assertThat(result.getSlotStepMinutes()).isEqualTo(30);
        assertThat(result.getAppointmentMarginMinutes()).isEqualTo(10);
        assertThat(result.getSlug()).isEqualTo("enlace-original");
        verify(repository).save(business);
    }

    @Test
    void update_savesExplicitIntervalAndMargin(){

        Business business = business(1L);
        business.setSlug("enlace-original");
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Nuevo nombre", "Calle Nueva 3", "910111222", "Peluquería",
                "10:00-19:00", 15, 30, null);

        BusinessResponseDto result = businessService.update(dto, 1L, 1L);

        assertThat(result.getSlotStepMinutes()).isEqualTo(15);
        assertThat(result.getAppointmentMarginMinutes()).isEqualTo(30);
    }

    @Test
    void update_rejectsSlotStepOutsideAllowedOptions(){

        Business business = business(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Nuevo nombre", "Calle Nueva 3", "910111222", "Peluquería",
                "10:00-19:00", 45, 0, null);

        assertThatThrownBy(() -> businessService.update(dto, 1L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasMessageContaining("5, 10, 15, 20, 30, 60");

        verify(repository, never()).save(any());
    }

    @Test
    void update_rejectsMarginOutsideAllowedOptions(){

        Business business = business(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Nuevo nombre", "Calle Nueva 3", "910111222", "Peluquería",
                "10:00-19:00", 15, 20, null);

        assertThatThrownBy(() -> businessService.update(dto, 1L, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasMessageContaining("0, 5, 10, 15, 30");

        verify(repository, never()).save(any());
    }

    @Test
    void create_usesFifteenMinuteIntervalAndZeroMarginByDefault(){
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug(anyString())).thenReturn(false);

        BusinessRequestDto dto = new BusinessRequestDto(
                "Peluquería Ñandú", "Calle Mayor 1", "910000000", "Peluquería",
                "09:00-20:00", null, null, null);

        BusinessResponseDto result = businessService.create(dto, 1L);

        assertThat(result.getSlotStepMinutes()).isEqualTo(15);
        assertThat(result.getAppointmentMarginMinutes()).isZero();
    }

    @Test
    void findBySlug_returnsBusiness_whenItIsActive(){

        Business business = business(1L);
        business.setSlug("mi-local");
        when(repository.findBySlug("mi-local")).thenReturn(Optional.of(business));

        BusinessResponseDto result = businessService.findBySlug("mi-local");

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getSlug()).isEqualTo("mi-local");
    }

    @Test
    void findBySlug_throws_whenBusinessDoesNotExist(){

        when(repository.findBySlug("no-existe")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> businessService.findBySlug("no-existe"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findBySlug_throws_whenBusinessIsInactive(){

        Business business = business(1L);
        business.setSlug("mi-local");
        business.setActive(false);
        when(repository.findBySlug("mi-local")).thenReturn(Optional.of(business));

        assertThatThrownBy(() -> businessService.findBySlug("mi-local"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void create_normalizesValidPhoneAndRejectsInvalidPhone() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug(anyString())).thenReturn(false);

        BusinessRequestDto valid = new BusinessRequestDto(
                "Studio Bella", "Calle Mayor 1", "910 111 222", "Peluquería",
                "09:00-18:00", 15, 0, null);
        BusinessResponseDto created = businessService.create(valid, 1L);

        assertThat(created.getPhone()).isEqualTo("+34910111222");
        ArgumentCaptor<Business> saved = ArgumentCaptor.forClass(Business.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getPhone()).isEqualTo("+34910111222");

        for (String invalid : new String[]{"910 111 222 A", "910111", "000000000", "+1234567"}) {
            BusinessRequestDto dto = new BusinessRequestDto(
                    "Studio Bella", "Calle Mayor 1", invalid, "Peluquería",
                    "09:00-18:00", 15, 0, null);
            assertThatThrownBy(() -> businessService.create(dto, 1L))
                    .as("telefono %s", invalid)
                    .isInstanceOf(InvalidPhoneException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_PHONE");
        }
        verify(repository).save(saved.getValue());
    }

    @Test
    void create_withStructuredShifts_savesSplitHoursAndUsesSummaryFallback() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));
        when(repository.existsBySlug(anyString())).thenReturn(false);
        when(businessScheduleRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Studio Bella", "Calle Mayor 1", "910000000", "Peluquería",
                "", 15, 0, null,
                List.of(
                        schedule(DayOfWeek.MONDAY, 9, 0, 14, 0),
                        schedule(DayOfWeek.MONDAY, 16, 0, 20, 0),
                        schedule(DayOfWeek.TUESDAY, 9, 0, 18, 0)));

        BusinessResponseDto result = businessService.create(dto, 1L);

        assertThat(result.getShifts()).hasSize(3);
        assertThat(result.getOpeningHours())
                .contains("Lun 09:00-14:00, 16:00-20:00")
                .contains("Mar 09:00-18:00");
        ArgumentCaptor<Business> captor = ArgumentCaptor.forClass(Business.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getOpeningHours()).isNotBlank();
    }

    @Test
    void create_rejectsOverlappingBusinessShiftsOnSameDay() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Studio Bella", "Calle Mayor 1", "910000000", "Peluquería",
                "09:00-20:00", 15, 0, null,
                List.of(
                        schedule(DayOfWeek.MONDAY, 9, 0, 14, 0),
                        schedule(DayOfWeek.MONDAY, 13, 0, 18, 0)));

        assertThatThrownBy(() -> businessService.create(dto, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_BUSINESS_SCHEDULE");

        verify(repository, never()).save(any());
        verify(businessScheduleRepository, never()).saveAll(any());
    }

    @Test
    void create_rejectsBusinessShiftWhoseEndIsNotAfterStart() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Studio Bella", "Calle Mayor 1", "910000000", "Peluquería",
                "09:00-20:00", 15, 0, null,
                List.of(schedule(DayOfWeek.MONDAY, 14, 0, 14, 0)));

        assertThatThrownBy(() -> businessService.create(dto, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_BUSINESS_SCHEDULE");

        verify(repository, never()).save(any());
    }

    @Test
    void create_withoutShiftsRequiresLegacyOpeningHours() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(owner()));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Studio Bella", "Calle Mayor 1", "910000000", "Peluquería",
                "  ", 15, 0, null, List.of());

        assertThatThrownBy(() -> businessService.create(dto, 1L))
                .isInstanceOf(InvalidBusinessSettingsException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_OPENING_HOURS");

        verify(repository, never()).save(any());
    }

    @Test
    void update_replacesBusinessShiftsAndCanClearThemToLegacyText() {
        Business business = business(1L);
        business.setOpeningHours("09:00-20:00");
        when(repository.findById(1L)).thenReturn(Optional.of(business));
        BusinessSchedule existing = new BusinessSchedule(5L, business, DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(18, 0));
        when(businessScheduleRepository.findByBusiness(business)).thenReturn(List.of(existing));
        when(businessScheduleRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        BusinessRequestDto withShifts = new BusinessRequestDto(
                "Studio", "Calle 1", "910000000", "Peluquería", "09:00-18:00",
                15, 0, null, List.of(schedule(DayOfWeek.TUESDAY, 10, 0, 14, 0)));
        BusinessResponseDto result = businessService.update(withShifts, 1L, 1L);
        assertThat(result.getShifts()).hasSize(1);
        verify(businessScheduleRepository).deleteAll(List.of(existing));

        BusinessRequestDto clearShifts = new BusinessRequestDto(
                "Studio", "Calle 1", "910000000", "Peluquería", "09:00-19:00",
                15, 0, null, List.of());
        when(businessScheduleRepository.findByBusiness(business)).thenReturn(List.of());
        BusinessResponseDto fallback = businessService.update(clearShifts, 1L, 1L);
        assertThat(fallback.getShifts()).isEmpty();
        assertThat(fallback.getOpeningHours()).isEqualTo("09:00-19:00");
    }

    @Test
    void update_rejectsInvalidChangedPhoneAndPreservesLegacyInvalidPhoneUnchanged() {
        Business business = business(1L);
        business.setPhone("600 ABC 111");
        when(repository.findById(1L)).thenReturn(Optional.of(business));

        BusinessRequestDto invalid = new BusinessRequestDto(
                "Studio", "Calle 1", "600 12", "Peluquería",
                "09:00-18:00", 15, 0, null);
        assertThatThrownBy(() -> businessService.update(invalid, 1L, 1L))
                .isInstanceOf(InvalidPhoneException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_PHONE");
        verify(repository, never()).save(any());

        BusinessRequestDto unchanged = new BusinessRequestDto(
                "Studio", "Calle 1", " 600 ABC 111 ", "Peluquería",
                "09:00-18:00", 15, 0, null);
        BusinessResponseDto result = businessService.update(unchanged, 1L, 1L);

        assertThat(result.getPhone()).isEqualTo("600 ABC 111");
        verify(repository).save(business);
    }

    @Test
    void update_preservesBusinessShiftsWhenFieldIsOmitted() {
        Business business = business(1L);
        business.setOpeningHours("09:00-20:00");
        BusinessSchedule existing = new BusinessSchedule(5L, business, DayOfWeek.MONDAY,
                LocalTime.of(9, 0), LocalTime.of(18, 0));
        when(repository.findById(1L)).thenReturn(Optional.of(business));
        when(businessScheduleRepository.findByBusiness(business)).thenReturn(List.of(existing));

        BusinessRequestDto dto = new BusinessRequestDto(
                "Studio", "Calle 1", "910000000", "Peluquería", "09:00-20:00",
                15, 0, null);
        BusinessResponseDto result = businessService.update(dto, 1L, 1L);

        assertThat(result.getShifts()).hasSize(1);
        verify(businessScheduleRepository, never()).deleteAll(any());
    }

    private BusinessScheduleRequestDto schedule(DayOfWeek day, int startHour, int startMinute,
                                                int endHour, int endMinute) {
        return new BusinessScheduleRequestDto(day, LocalTime.of(startHour, startMinute),
                LocalTime.of(endHour, endMinute));
    }

    private User owner(){
        User owner = new User();
        owner.setId(1L);
        owner.setName("Owner");
        return owner;
    }

    private BusinessRequestDto request(String name, String slug){
        return new BusinessRequestDto(name, "Calle Mayor 1", "910000000", "Peluquería",
                "09:00-20:00", 30, slug);
    }

    private Business business(Long id){
        User owner = new User();
        owner.setId(1L);
        owner.setName("Owner");
        Business business = new Business();
        business.setId(id);
        business.setName("Business " + id);
        business.setOwner(owner);
        business.setActive(true);
        return business;
    }

    private Employee employee(Long id, Business business){
        Employee employee = new Employee();
        employee.setId(id);
        employee.setName("Ana");
        employee.setBusiness(business);
        employee.setActive(true);
        return employee;
    }

    private ServiceOffering serviceOffering(Long id, Business business){
        ServiceOffering serviceOffering = new ServiceOffering();
        serviceOffering.setId(id);
        serviceOffering.setName("Corte");
        serviceOffering.setBusiness(business);
        serviceOffering.setActive(true);
        return serviceOffering;
    }

}
