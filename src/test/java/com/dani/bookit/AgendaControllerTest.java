package com.dani.bookit;

import com.dani.bookit.entities.Appointment;
import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.Status;
import com.dani.bookit.entities.TimeOff;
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
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato real de la agenda del propietario: ownership, rango maximo,
 * exclusion de canceladas, filtro por empleado y bloqueos incluidos.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class AgendaControllerTest {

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
	private Employee secondEmployee;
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

		owner = userRepository.save(new User(null, "Owner", "owner@agenda.com", "x",
				"600000000", Role.BUSINESS_OWNER));
		otherOwner = userRepository.save(new User(null, "Other", "other@agenda.com", "x",
				"600000001", Role.BUSINESS_OWNER));
		business = businessRepository.save(new Business(null, "Studio Agenda", "C/ Mayor 1",
				"910000000", "Peluquería", "09:00-20:00", 30, true, owner, "studio-agenda"));
		employee = employeeRepository.save(new Employee(null, "Ana", true, business, null));
		secondEmployee = employeeRepository.save(new Employee(null, "Luis", true, business, null));
		service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 60, true, business));

		targetDay = LocalDate.now(clock).plusDays(2);
	}

	@Test
	void returnsAppointmentsAndTimeOffs_excludingCancelledByDefault() throws Exception {
		saveAppointment(targetDay.atTime(10, 0), Status.CONFIRMED, employee);
		saveAppointment(targetDay.atTime(11, 0), Status.CANCELLED, employee);
		saveAppointment(targetDay.atTime(12, 0), Status.PENDING, secondEmployee);
		timeOffRepository.save(new TimeOff(null, targetDay.atTime(13, 0), targetDay.atTime(14, 0),
				"Descanso", employee));

		mockMvc.perform(get(agendaUrl(targetDay, targetDay))
						.header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.from").value(targetDay.toString()))
				.andExpect(jsonPath("$.to").value(targetDay.toString()))
				.andExpect(jsonPath("$.appointments.length()").value(2))
				.andExpect(jsonPath("$.appointments[0].appointmentDateTime").value(targetDay + "T10:00:00"))
				.andExpect(jsonPath("$.appointments[0].serviceOfferingDuration").value(60))
				.andExpect(jsonPath("$.appointments[0].clientPhone").value("600111222"))
				.andExpect(jsonPath("$.appointments[1].appointmentDateTime").value(targetDay + "T12:00:00"))
				.andExpect(jsonPath("$.timeOffs.length()").value(1))
				.andExpect(jsonPath("$.timeOffs[0].reason").value("Descanso"))
				.andExpect(jsonPath("$.timeOffs[0].employeeName").value("Ana"));
	}

	@Test
	void includesCancelledAppointments_whenRequested() throws Exception {
		saveAppointment(targetDay.atTime(10, 0), Status.CONFIRMED, employee);
		saveAppointment(targetDay.atTime(11, 0), Status.CANCELLED, employee);

		mockMvc.perform(get(agendaUrl(targetDay, targetDay))
						.param("includeCancelled", "true")
						.header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.appointments.length()").value(2));
	}

	@Test
	void filtersAgendaByEmployee() throws Exception {
		saveAppointment(targetDay.atTime(10, 0), Status.CONFIRMED, employee);
		saveAppointment(targetDay.atTime(12, 0), Status.CONFIRMED, secondEmployee);
		timeOffRepository.save(new TimeOff(null, targetDay.atTime(13, 0), targetDay.atTime(14, 0),
				"Descanso", secondEmployee));

		mockMvc.perform(get(agendaUrl(targetDay, targetDay))
						.param("employeeId", employee.getId().toString())
						.header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.appointments.length()").value(1))
				.andExpect(jsonPath("$.appointments[0].employeeId").value(employee.getId()))
				.andExpect(jsonPath("$.timeOffs.length()").value(0));
	}

	@Test
	void returns403WhenBusinessBelongsToAnotherOwner() throws Exception {
		mockMvc.perform(get(agendaUrl(targetDay, targetDay))
						.header("Authorization", bearer(otherOwner)))
				.andExpect(status().isForbidden());
	}

	@Test
	void returns400WhenRangeExceedsFourteenDays() throws Exception {
		mockMvc.perform(get(agendaUrl(targetDay, targetDay.plusDays(14)))
						.header("Authorization", bearer(owner)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void returns400WhenToIsBeforeFrom() throws Exception {
		mockMvc.perform(get(agendaUrl(targetDay, targetDay.minusDays(1)))
						.header("Authorization", bearer(owner)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void returns404WhenEmployeeBelongsToAnotherBusiness() throws Exception {
		Business otherBusiness = businessRepository.save(new Business(null, "Otro Studio", "C/ Sol 2",
				"910000001", "Peluquería", "09:00-20:00", 30, true, owner, "otro-studio-agenda"));
		Employee otherEmployee = employeeRepository.save(
				new Employee(null, "Marta", true, otherBusiness, null));

		mockMvc.perform(get(agendaUrl(targetDay, targetDay))
						.param("employeeId", otherEmployee.getId().toString())
						.header("Authorization", bearer(owner)))
				.andExpect(status().isNotFound());
	}

	private void saveAppointment(LocalDateTime start, Status status, Employee assignedEmployee) {
		appointmentRepository.save(new Appointment(null, start, null, status, null, service,
				assignedEmployee, "Invitada", "600111222", null, null));
	}

	private String agendaUrl(LocalDate from, LocalDate to) {
		return "/api/businesses/" + business.getId() + "/agenda?from=" + from + "&to=" + to;
	}

	private String bearer(User user) {
		return "Bearer " + jwtService.generateToken(user.getEmail());
	}

}
