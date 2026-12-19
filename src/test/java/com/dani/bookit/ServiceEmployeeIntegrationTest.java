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
import com.dani.bookit.mappers.AppointmentMapper;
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
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contrato real de la asociación servicio-empleado (V10): permisos, valores por
 * defecto, disponibilidad, alta manual y conservación de citas existentes.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class ServiceEmployeeIntegrationTest {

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
	private TimeOffRepository timeOffRepository;
	@Autowired
	private EmployeeScheduleRepository employeeScheduleRepository;
	@Autowired
	private ServiceEmployeeRepository serviceEmployeeRepository;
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
	private Business otherBusiness;
	private Employee ana;
	private Employee luis;
	private Employee foreignEmployee;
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

		owner = userRepository.save(new User(null, "Owner", "owner@assoc.test", "x",
				"600000000", Role.BUSINESS_OWNER));
		otherOwner = userRepository.save(new User(null, "Other", "other@assoc.test", "x",
				"600000001", Role.BUSINESS_OWNER));
		business = businessRepository.save(new Business(null, "Studio Asociaciones", "C/ Mayor 1",
				"910000000", "Peluquería", "09:00-20:00", 30, true, owner, "studio-asociaciones"));
		otherBusiness = businessRepository.save(new Business(null, "Otro Studio", "C/ Sol 2",
				"910000001", "Peluquería", "09:00-20:00", 30, true, owner, "otro-studio-asoc"));
		ana = employeeRepository.save(new Employee(null, "Ana", true, business, null));
		luis = employeeRepository.save(new Employee(null, "Luis", true, business, null));
		foreignEmployee = employeeRepository.save(
				new Employee(null, "Ajeno", true, otherBusiness, null));
		targetDay = LocalDate.now(clock).plusDays(2);
		for (Employee employee : List.of(ana, luis)) {
			EmployeeSchedule schedule = new EmployeeSchedule();
			schedule.setEmployee(employee);
			schedule.setDayOfWeek(targetDay.getDayOfWeek());
			schedule.setStartTime(LocalTime.of(9, 0));
			schedule.setEndTime(LocalTime.of(20, 0));
			employeeScheduleRepository.save(schedule);
		}
	}

	@Test
	void createService_associatesAllEmployeesByDefault() throws Exception {
		mockMvc.perform(post("/api/services")
						.param("businessId", business.getId().toString())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Corte","description":"Corte clásico","price":20.0,"duration":30}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.employeeIds",
						containsInAnyOrder(ana.getId().intValue(), luis.getId().intValue())));

		assertThat(serviceEmployeeRepository.findAll()).hasSize(2);
	}

	@Test
	void createService_associatesOnlySelectedEmployees() throws Exception {
		mockMvc.perform(post("/api/services")
						.param("businessId", business.getId().toString())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Tinte","description":"Color","price":40.0,"duration":60,"employeeIds":[%d]}
								""".formatted(ana.getId())))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.employeeIds", contains(ana.getId().intValue())));

		ServiceOffering service = serviceOfferingRepository.findAll().get(0);
		assertThat(serviceEmployeeRepository.findByServiceOfferingId(service.getId()))
				.extracting(link -> link.getEmployee().getId())
				.containsExactly(ana.getId());
	}

	@Test
	void createService_rejectsEmptyForeignAndUnauthorizedRequests() throws Exception {
		mockMvc.perform(post("/api/services")
						.param("businessId", business.getId().toString())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Vacío","description":"Sin equipo","price":20.0,"duration":30,"employeeIds":[]}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("SERVICE_EMPLOYEES_REQUIRED"));

		mockMvc.perform(post("/api/services")
						.param("businessId", business.getId().toString())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Ajeno","description":"Empleado de otro negocio","price":20.0,"duration":30,"employeeIds":[%d]}
								""".formatted(foreignEmployee.getId())))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));

		mockMvc.perform(post("/api/services")
						.param("businessId", business.getId().toString())
						.header("Authorization", bearer(otherOwner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"No autorizado","description":"Otro propietario","price":20.0,"duration":30,"employeeIds":[%d]}
								""".formatted(ana.getId())))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		assertThat(serviceOfferingRepository.findAll()).isEmpty();
		assertThat(serviceEmployeeRepository.findAll()).isEmpty();
	}

	@Test
	void newEmployeeIsAssociatedToAllExistingServices() throws Exception {
		ServiceOffering corte = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 30, true, business));
		ServiceOffering tinte = serviceOfferingRepository.save(
				new ServiceOffering(null, "Tinte", "Color", 40.0, 60, true, business));
		serviceEmployeeRepository.save(new ServiceEmployee(corte, ana));
		serviceEmployeeRepository.save(new ServiceEmployee(tinte, ana));

		mockMvc.perform(post("/api/employees")
						.param("businessId", business.getId().toString())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Marta"}
								"""))
				.andExpect(status().isCreated());

		Employee marta = employeeRepository.findAll().stream()
				.filter(employee -> "Marta".equals(employee.getName()))
				.findFirst()
				.orElseThrow();
		assertThat(serviceEmployeeRepository.findByServiceOfferingId(corte.getId()))
				.extracting(link -> link.getEmployee().getId())
				.containsExactlyInAnyOrder(ana.getId(), marta.getId());
		assertThat(serviceEmployeeRepository.findByServiceOfferingId(tinte.getId()))
				.extracting(link -> link.getEmployee().getId())
				.containsExactlyInAnyOrder(ana.getId(), marta.getId());

		mockMvc.perform(get("/api/businesses/{id}/services", business.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].employeeIds",
						containsInAnyOrder(ana.getId().intValue(), marta.getId().intValue())));
	}

	@Test
	void updateService_replacesAssociationsWithoutTouchingExistingAppointments()
			throws Exception {
		ServiceOffering service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 30, true, business));
		serviceEmployeeRepository.save(new ServiceEmployee(service, ana));
		serviceEmployeeRepository.save(new ServiceEmployee(service, luis));
		Appointment existing = appointmentRepository.save(new Appointment(null,
				targetDay.atTime(10, 0), null, Status.CONFIRMED, null, service, ana,
				"María", "600123456", null, null));
		AppointmentMapper.snapshotService(existing, service);
		existing = appointmentRepository.save(existing);

		mockMvc.perform(patch("/api/services/{id}", service.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Corte","description":"Corte clásico","price":20.0,"duration":30,"employeeIds":[%d]}
								""".formatted(luis.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.employeeIds", contains(luis.getId().intValue())));

		Appointment reloaded = appointmentRepository.findById(existing.getId()).orElseThrow();
		assertThat(reloaded.getEmployee().getId()).isEqualTo(ana.getId());
		assertThat(reloaded.getServiceName()).isEqualTo("Corte");
		assertThat(reloaded.getStatus()).isEqualTo(Status.CONFIRMED);

		mockMvc.perform(get("/api/availability")
						.param("employeeId", ana.getId().toString())
						.param("serviceOfferingId", service.getId().toString())
						.param("date", targetDay.toString()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("SERVICE_NOT_OFFERED_BY_EMPLOYEE"));

		mockMvc.perform(get("/api/availability")
						.param("employeeId", luis.getId().toString())
						.param("serviceOfferingId", service.getId().toString())
						.param("date", targetDay.toString()))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/businesses/{id}/appointments/manual", business.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(manualBody(ana, service, targetDay.atTime(11, 0))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("SERVICE_NOT_OFFERED_BY_EMPLOYEE"));

		assertThat(appointmentRepository.findAll()).hasSize(1);
	}

	@Test
	void inactiveEmployeeIsHiddenFromNewBookingsButKeepsExistingAppointments()
			throws Exception {
		ServiceOffering service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 30, true, business));
		serviceEmployeeRepository.save(new ServiceEmployee(service, ana));
		Appointment existing = appointmentRepository.save(new Appointment(null,
				targetDay.atTime(10, 0), null, Status.CONFIRMED, null, service, ana,
				"María", "600123456", null, null));

		mockMvc.perform(patch("/api/employees/{id}/deactivate", ana.getId())
						.header("Authorization", bearer(owner)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/availability")
						.param("employeeId", ana.getId().toString())
						.param("serviceOfferingId", service.getId().toString())
						.param("date", targetDay.toString()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("EMPLOYEE_INACTIVE"));

		mockMvc.perform(post("/api/businesses/{id}/appointments/manual", business.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content(manualBody(ana, service, targetDay.atTime(11, 0))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("EMPLOYEE_INACTIVE"));

		assertThat(appointmentRepository.findById(existing.getId())).isPresent();
		assertThat(appointmentRepository.findAll()).hasSize(1);
	}

	@Test
	void updateService_isProtectedByOwnershipAndRequiresAnEmployee() throws Exception {
		ServiceOffering service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 30, true, business));
		serviceEmployeeRepository.save(new ServiceEmployee(service, ana));

		mockMvc.perform(patch("/api/services/{id}", service.getId())
						.header("Authorization", bearer(otherOwner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Cambiado","description":"Corte","price":20.0,"duration":30,"employeeIds":[%d]}
								""".formatted(luis.getId())))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		mockMvc.perform(patch("/api/services/{id}", service.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Cambiado","description":"Corte","price":20.0,"duration":30,"employeeIds":[]}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("SERVICE_EMPLOYEES_REQUIRED"));

		assertThat(serviceOfferingRepository.findById(service.getId()).orElseThrow().getName())
				.isEqualTo("Corte");
		assertThat(serviceEmployeeRepository.findByServiceOfferingId(service.getId()))
				.extracting(link -> link.getEmployee().getId())
				.containsExactly(ana.getId());
	}

	private String manualBody(Employee employee, ServiceOffering service,
			java.time.LocalDateTime dateTime) {
		return """
				{"employeeId":%d,"serviceId":%d,"appointmentDateTime":"%s","guestName":"María","guestPhone":"600123456"}
				""".formatted(employee.getId(), service.getId(), dateTime);
	}

	private String bearer(User user) {
		return "Bearer " + jwtService.generateToken(user.getEmail());
	}

}
