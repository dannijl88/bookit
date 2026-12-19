package com.dani.bookit;

import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.EmployeeSchedule;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.ServiceEmployee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.Status;
import com.dani.bookit.entities.User;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceEmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.TimeOffRepository;
import com.dani.bookit.repositories.UserRepository;
import com.dani.bookit.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato real del alta manual de citas del propietario: autenticación JWT,
 * ownership del negocio, validación del intervalo y creación de una cita de
 * invitado confirmada. Usa PostgreSQL real para cubrir también el check de V7
 * y la normalización del teléfono al persistir.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class ManualAppointmentControllerTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JwtService jwtService;
	@Autowired
	private Clock clock;
	@Autowired
	private AppointmentRepository appointmentRepository;
	@Autowired
	private EmployeeScheduleRepository employeeScheduleRepository;
	@Autowired
	private TimeOffRepository timeOffRepository;
	@Autowired
	private ServiceOfferingRepository serviceOfferingRepository;
	@Autowired
	private ServiceEmployeeRepository serviceEmployeeRepository;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private BusinessRepository businessRepository;
	@Autowired
	private UserRepository userRepository;

	private User owner;
	private User otherOwner;
	private Business business;
	private Employee employee;
	private ServiceOffering service;
	private LocalDate targetDay;

	@BeforeEach
	void setUp() {
		appointmentRepository.deleteAll();
		timeOffRepository.deleteAll();
		employeeScheduleRepository.deleteAll();
		serviceEmployeeRepository.deleteAll();
		serviceOfferingRepository.deleteAll();
		employeeRepository.deleteAll();
		businessRepository.deleteAll();
		userRepository.deleteAll();

		owner = userRepository.save(new User(null, "Owner", "owner@manual.com", "x",
				"600000000", Role.BUSINESS_OWNER));
		otherOwner = userRepository.save(new User(null, "Other", "other@manual.com", "x",
				"600000001", Role.BUSINESS_OWNER));
		business = businessRepository.save(new Business(null, "Studio Manual", "C/ Mayor 1",
				"910000000", "Peluquería", "09:00-20:00", 30, true, owner, "studio-manual"));
		employee = employeeRepository.save(new Employee(null, "Ana", true, business, null));
		service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 60, true, business));
		serviceEmployeeRepository.save(new ServiceEmployee(service, employee));

		targetDay = LocalDate.now(clock).plusDays(2);
		EmployeeSchedule schedule = new EmployeeSchedule();
		schedule.setEmployee(employee);
		schedule.setDayOfWeek(targetDay.getDayOfWeek());
		schedule.setStartTime(LocalTime.of(9, 0));
		schedule.setEndTime(LocalTime.of(20, 0));
		employeeScheduleRepository.save(schedule);
	}

	@Test
	void createsConfirmedGuestAppointmentWithEmail() throws Exception {
		LocalDateTime start = targetDay.atTime(10, 0);

		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(start, "maria@example.com")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.clientName").value("María López"))
				.andExpect(jsonPath("$.clientPhone").value("+34600123456"))
				.andExpect(jsonPath("$.clientEmail").value("maria@example.com"));

		List<Appointment> saved = appointmentRepository.findAll();
		assertThat(saved).hasSize(1);
		Appointment appointment = saved.get(0);
		assertThat(appointment.getStatus()).isEqualTo(Status.CONFIRMED);
		assertThat(appointment.getClient()).isNull();
		assertThat(appointment.getGuestName()).isEqualTo("María López");
		assertThat(appointment.getGuestPhone()).isEqualTo("+34600123456");
		assertThat(appointment.getGuestEmail()).isEqualTo("maria@example.com");
	}

	@Test
	void rejectsInvalidGuestPhoneWithStableCode() throws Exception {
		LocalDateTime start = targetDay.atTime(10, 0);
		String invalidBody = body(start, null).replace("+34 600-123-456", "600 CALL 456");

		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(invalidBody))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PHONE"));

		assertThat(appointmentRepository.findAll()).isEmpty();
	}

	@Test
	void createsConfirmedGuestAppointmentWithoutEmail() throws Exception {
		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(10, 0), null)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.clientEmail").doesNotExist());

		assertThat(appointmentRepository.findAll()).hasSize(1);
	}

	@Test
	void acceptsTimeThatIsNotInTheSuggestedSlotStep() throws Exception {
		// 10:35 no es múltiplo del paso 30, pero es una hora libre dentro del
		// turno: la cita manual no está limitada a la lista de huecos.
		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(10, 35), null)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"));
	}

	@Test
	void returns403WhenBusinessBelongsToAnotherOwner() throws Exception {
		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(otherOwner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(10, 0), null)))
				.andExpect(status().isForbidden());

		assertThat(appointmentRepository.findAll()).isEmpty();
	}

	@Test
	void returns400WhenDateIsInThePast() throws Exception {
		LocalDateTime past = LocalDateTime.now(clock).minusDays(1).withHour(10).withMinute(0);

		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(past, null)))
				.andExpect(status().isBadRequest());

		assertThat(appointmentRepository.findAll()).isEmpty();
	}

	@Test
	void returns400WhenTimeIsNotMultipleOfFiveMinutes() throws Exception {
		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(10, 32), null)))
				.andExpect(status().isBadRequest());

		assertThat(appointmentRepository.findAll()).isEmpty();
	}

	@Test
	void returns404WhenEmployeeBelongsToAnotherBusiness() throws Exception {
		Business otherBusiness = businessRepository.save(new Business(null, "Otro Studio", "C/ Sol 2",
				"910000001", "Peluquería", "09:00-20:00", 30, true, owner, "otro-studio"));
		Employee otherEmployee = employeeRepository.save(
				new Employee(null, "Luis", true, otherBusiness, null));

		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyWithEmployee(targetDay.atTime(10, 0), null, otherEmployee.getId())))
				.andExpect(status().isNotFound());

		assertThat(appointmentRepository.findAll()).isEmpty();
	}

	@Test
	void returns404WhenEmployeeDoesNotOfferTheService() throws Exception {
		ServiceOffering otherService = serviceOfferingRepository.save(
				new ServiceOffering(null, "Peinado", "Peinado eventos", 25.0, 30, true, business));

		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(bodyWithService(targetDay.atTime(10, 0), otherService.getId())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("SERVICE_NOT_OFFERED_BY_EMPLOYEE"));

		assertThat(appointmentRepository.findAll()).isEmpty();
	}

	@Test
	void returns409WhenNewAppointmentPartiallyOverlapsAnActiveOne() throws Exception {
		appointmentRepository.save(new Appointment(null, targetDay.atTime(10, 0), null,
				Status.CONFIRMED, null, service, employee, "Existente", "600999999", null, null));

		mockMvc.perform(post(manualUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(10, 30), null)))
				.andExpect(status().isConflict());

		assertThat(appointmentRepository.findAll()).hasSize(1);
	}

	private String manualUrl() {
		return "/api/businesses/" + business.getId() + "/appointments/manual";
	}

	private String bearer(User user) {
		return "Bearer " + jwtService.generateToken(user.getEmail());
	}

	private String body(LocalDateTime start, String email) {
		return bodyWithEmployee(start, email, employee.getId());
	}

	private String bodyWithEmployee(LocalDateTime start, String email, Long employeeId) {
		return bodyWithIds(start, email, employeeId, service.getId());
	}

	private String bodyWithService(LocalDateTime start, Long serviceId) {
		return bodyWithIds(start, null, employee.getId(), serviceId);
	}

	private String bodyWithIds(LocalDateTime start, String email, Long employeeId, Long serviceId) {
		String emailJson = email == null ? "null" : "\"" + email + "\"";
		return String.format(
				"{\"employeeId\":%d,\"serviceId\":%d,\"appointmentDateTime\":\"%s\","
						+ "\"guestName\":\"María López\",\"guestPhone\":\"+34 600-123-456\","
						+ "\"guestEmail\":%s}",
				employeeId, serviceId, start, emailJson);
	}

}
