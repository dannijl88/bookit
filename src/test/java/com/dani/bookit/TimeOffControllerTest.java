package com.dani.bookit;

import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.Status;
import com.dani.bookit.entities.User;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato del alta de bloqueos: devuelve las citas activas afectadas pero no
 * cancela ninguna. Usa PostgreSQL real para validar el calculo de solape con
 * la duracion del servicio y el indice/consulta nativa.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class TimeOffControllerTest {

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
		serviceOfferingRepository.deleteAll();
		employeeRepository.deleteAll();
		businessRepository.deleteAll();
		userRepository.deleteAll();

		owner = userRepository.save(new User(null, "Owner", "owner@timeoff.com", "x",
				"600000000", Role.BUSINESS_OWNER));
		otherOwner = userRepository.save(new User(null, "Other", "other@timeoff.com", "x",
				"600000001", Role.BUSINESS_OWNER));
		business = businessRepository.save(new Business(null, "Studio Bloqueos", "C/ Mayor 1",
				"910000000", "Peluquería", "09:00-20:00", 30, true, owner, "studio-bloqueos"));
		employee = employeeRepository.save(new Employee(null, "Ana", true, business, null));
		service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 60, true, business));
		targetDay = LocalDate.now(clock).plusDays(2);
	}

	@Test
	void createsTimeOff_andReturnsConflicts_withoutCancellingThem() throws Exception {
		Appointment appointment = saveAppointment(targetDay.atTime(10, 0), Status.CONFIRMED);

		mockMvc.perform(post(timeOffUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atStartOfDay(), targetDay.plusDays(1).atStartOfDay(),
								"Vacaciones")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.timeOff.id").isNumber())
				.andExpect(jsonPath("$.timeOff.reason").value("Vacaciones"))
				.andExpect(jsonPath("$.conflicts.length()").value(1))
				.andExpect(jsonPath("$.conflicts[0].id").value(appointment.getId()))
				.andExpect(jsonPath("$.conflicts[0].status").value("CONFIRMED"))
				.andExpect(jsonPath("$.conflicts[0].clientName").value("Invitada"))
				.andExpect(jsonPath("$.conflicts[0].clientPhone").value("600111222"));

		assertThat(timeOffRepository.findAll()).hasSize(1);
		// La cita sigue activa: el bloqueo solo avisa, no cancela.
		assertThat(appointmentRepository.findById(appointment.getId()).orElseThrow().getStatus())
				.isEqualTo(Status.CONFIRMED);
	}

	@Test
	void createsTimeOff_withoutConflicts_whenNoAppointmentOverlaps() throws Exception {
		saveAppointment(targetDay.atTime(16, 0), Status.CONFIRMED);

		mockMvc.perform(post(timeOffUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(9, 0), targetDay.atTime(12, 0), "Médico")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.timeOff.reason").value("Médico"))
				.andExpect(jsonPath("$.conflicts.length()").value(0));
	}

	@Test
	void doesNotReportCancelledAppointmentsAsConflicts() throws Exception {
		saveAppointment(targetDay.atTime(10, 0), Status.CANCELLED);

		mockMvc.perform(post(timeOffUrl())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(9, 0), targetDay.atTime(12, 0), null)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.conflicts.length()").value(0));
	}

	@Test
	void returns403WhenEmployeeBelongsToAnotherOwner() throws Exception {
		mockMvc.perform(post(timeOffUrl())
						.header("Authorization", bearer(otherOwner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body(targetDay.atTime(9, 0), targetDay.atTime(12, 0), "Vacaciones")))
				.andExpect(status().isForbidden());

		assertThat(timeOffRepository.findAll()).isEmpty();
	}

	private Appointment saveAppointment(LocalDateTime start, Status status) {
		return appointmentRepository.save(new Appointment(null, start, null, status, null, service,
				employee, "Invitada", "600111222", null, null));
	}

	private String timeOffUrl() {
		return "/api/time-off?employeeId=" + employee.getId();
	}

	private String bearer(User user) {
		return "Bearer " + jwtService.generateToken(user.getEmail());
	}

	private String body(LocalDateTime start, LocalDateTime end, String reason) {
		String reasonJson = reason == null ? "null" : "\"" + reason + "\"";
		return String.format(
				"{\"startDatetime\":\"%s\",\"endDatetime\":\"%s\",\"reason\":%s}",
				start, end, reasonJson);
	}

}
