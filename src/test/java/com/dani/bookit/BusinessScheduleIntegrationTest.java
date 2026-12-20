package com.dani.bookit;

import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.EmployeeSchedule;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.ServiceEmployee;
import com.dani.bookit.entities.ServiceOffering;
import com.dani.bookit.entities.User;
import com.dani.bookit.repositories.AppointmentRepository;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.BusinessScheduleRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Horario de apertura estructurado (V11): se guarda y se muestra, pero nunca
 * filtra la disponibilidad, que sigue saliendo solo del horario del empleado.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class BusinessScheduleIntegrationTest {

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
	private BusinessScheduleRepository businessScheduleRepository;
	@Autowired
	private BusinessRepository businessRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private EmployeeScheduleRepository employeeScheduleRepository;
	@Autowired
	private ServiceEmployeeRepository serviceEmployeeRepository;
	@Autowired
	private ServiceOfferingRepository serviceOfferingRepository;
	@Autowired
	private AppointmentRepository appointmentRepository;
	@Autowired
	private TimeOffRepository timeOffRepository;

	private User owner;
	private User otherOwner;
	private Business business;

	@BeforeEach
	void setUp() {
		appointmentRepository.deleteAll();
		timeOffRepository.deleteAll();
		employeeScheduleRepository.deleteAll();
		serviceEmployeeRepository.deleteAll();
		serviceOfferingRepository.deleteAll();
		businessScheduleRepository.deleteAll();
		employeeRepository.deleteAll();
		businessRepository.deleteAll();
		userRepository.deleteAll();

		owner = userRepository.save(new User(null, "Owner", "owner@hours.test", "x",
				"600000000", Role.BUSINESS_OWNER));
		otherOwner = userRepository.save(new User(null, "Other", "other@hours.test", "x",
				"600000001", Role.BUSINESS_OWNER));
		business = businessRepository.save(new Business(null, "Studio Horas", "C/ Mayor 1",
				"910000000", "Peluquería", "09:00-20:00", 30, true, owner, "studio-horas"));
	}

	@Test
	void createUpdateAndReadStructuredShiftsWithFallbackToLegacyText() throws Exception {
		mockMvc.perform(post("/api/businesses")
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Studio Split","address":"C/ Sol 2","phone":"910000001",
								 "category":"Peluquería","slotStepMinutes":15,"appointmentMarginMinutes":0,
								 "shifts":[
								   {"dayOfWeek":"MONDAY","startTime":"09:00","endTime":"14:00"},
								   {"dayOfWeek":"MONDAY","startTime":"16:00","endTime":"20:00"},
								   {"dayOfWeek":"SATURDAY","startTime":"10:00","endTime":"14:00"}
								 ]}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.shifts", hasSize(3)))
				.andExpect(jsonPath("$.openingHours").isNotEmpty());

		Business created = businessRepository.findAll().stream()
				.filter(item -> "Studio Split".equals(item.getName()))
				.findFirst()
				.orElseThrow();
		assertThat(businessScheduleRepository.findByBusiness(created)).hasSize(3);

		mockMvc.perform(get("/api/businesses/{id}", created.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shifts", hasSize(3)))
				.andExpect(jsonPath("$.shifts[0].dayOfWeek").value("MONDAY"))
				.andExpect(jsonPath("$.shifts[0].startTime").value("09:00:00"));

		mockMvc.perform(patch("/api/businesses/{id}", created.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Studio Split","address":"C/ Sol 2","phone":"910000001",
								 "category":"Peluquería","openingHours":"09:00-18:00",
								 "slotStepMinutes":15,"appointmentMarginMinutes":0,"shifts":[]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shifts", hasSize(0)))
				.andExpect(jsonPath("$.openingHours").value("09:00-18:00"));

		assertThat(businessScheduleRepository.findByBusiness(created)).isEmpty();

		mockMvc.perform(get("/api/public/businesses/{slug}", created.getSlug()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.openingHours").value("09:00-18:00"))
				.andExpect(jsonPath("$.shifts", hasSize(0)));
	}

	@Test
	void rejectsOverlappingOrInvalidShiftsWithoutPartialUpdates() throws Exception {
		for (String body : new String[]{
				shiftBody("MONDAY", "09:00", "14:00", "MONDAY", "13:00", "18:00"),
				shiftBody("MONDAY", "14:00", "14:00", null, null, null)
		}) {
			mockMvc.perform(patch("/api/businesses/{id}", business.getId())
							.header("Authorization", bearer(owner))
							.contentType(MediaType.APPLICATION_JSON)
							.content(body))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("INVALID_BUSINESS_SCHEDULE"));
		}

		mockMvc.perform(patch("/api/businesses/{id}", business.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Studio Horas","address":"C/ Mayor 1","phone":"910000000",
								 "category":"Peluquería","openingHours":"",
								 "slotStepMinutes":15,"appointmentMarginMinutes":0,
								 "shifts":[]}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_OPENING_HOURS"));

		assertThat(businessScheduleRepository.findByBusiness(business)).isEmpty();
		assertThat(businessRepository.findById(business.getId()).orElseThrow().getName())
				.isEqualTo("Studio Horas");
	}

	@Test
	void updateRequiresOwnershipAndDoesNotChangeAnotherBusiness() throws Exception {
		mockMvc.perform(patch("/api/businesses/{id}", business.getId())
						.header("Authorization", bearer(otherOwner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Hackeado","address":"C/ Mayor 1","phone":"910000000",
								 "category":"Peluquería","openingHours":"09:00-20:00",
								 "slotStepMinutes":15,"appointmentMarginMinutes":0,
								 "shifts":[{"dayOfWeek":"MONDAY","startTime":"09:00","endTime":"14:00"}]}
								"""))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		assertThat(businessScheduleRepository.findByBusiness(business)).isEmpty();
		assertThat(businessRepository.findById(business.getId()).orElseThrow().getName())
				.isEqualTo("Studio Horas");
	}

	@Test
	void businessShiftsDoNotFilterAvailabilityWhichComesFromEmployeeSchedules()
			throws Exception {
		businessScheduleRepository.save(new com.dani.bookit.entities.BusinessSchedule(
				null, business, java.time.DayOfWeek.MONDAY,
				LocalTime.of(9, 0), LocalTime.of(10, 0)));
		LocalDate targetDay = LocalDate.now(clock).plusDays(2);
		Employee employee = employeeRepository.save(
				new Employee(null, "Ana", true, business, null));
		EmployeeSchedule schedule = new EmployeeSchedule();
		schedule.setEmployee(employee);
		schedule.setDayOfWeek(targetDay.getDayOfWeek());
		schedule.setStartTime(LocalTime.of(15, 0));
		schedule.setEndTime(LocalTime.of(18, 0));
		employeeScheduleRepository.save(schedule);
		ServiceOffering service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 30, true, business));
		serviceEmployeeRepository.save(new ServiceEmployee(service, employee));

		mockMvc.perform(get("/api/availability")
						.param("employeeId", employee.getId().toString())
						.param("serviceOfferingId", service.getId().toString())
						.param("date", targetDay.toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(6)));
	}

	@Test
	void editingBusinessShiftsInvalidatesBusinessesCache() throws Exception {
		// Crea un negocio con un turno estructurado (V11 viaja en BusinessResponseDto,
		// que esta cacheado bajo "businesses").
		mockMvc.perform(post("/api/businesses")
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Studio Cache","address":"C/ Sol 1","phone":"910000002",
								 "category":"Peluquería","slotStepMinutes":15,
								 "appointmentMarginMinutes":0,
								 "shifts":[{"dayOfWeek":"MONDAY","startTime":"09:00","endTime":"14:00"}]}
								"""))
				.andExpect(status().isCreated());

		Business businessCache = businessRepository.findAll().stream()
				.filter(item -> "Studio Cache".equals(item.getName()))
				.findFirst()
				.orElseThrow();

		// Primera lectura: popula el caché "businesses" (entrada id-<id>) con el turno LUNES.
		mockMvc.perform(get("/api/businesses/{id}", businessCache.getId())
						.header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shifts", hasSize(1)))
				.andExpect(jsonPath("$.shifts[0].dayOfWeek").value("MONDAY"));

		// Edicion: sustituye el turno por uno distinto (MIERCOLES).
		// update lleva @CacheEvict(value = "businesses", allEntries = true), por lo que
		// el turno cacheado debe invalidarse y no servirse en la siguiente lectura.
		mockMvc.perform(patch("/api/businesses/{id}", businessCache.getId())
						.header("Authorization", bearer(owner))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Studio Cache","address":"C/ Sol 1","phone":"910000002",
								 "category":"Peluquería","openingHours":"09:00-20:00",
								 "slotStepMinutes":15,"appointmentMarginMinutes":0,
								 "shifts":[{"dayOfWeek":"WEDNESDAY","startTime":"10:00","endTime":"12:00"}]}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shifts", hasSize(1)))
				.andExpect(jsonPath("$.shifts[0].dayOfWeek").value("WEDNESDAY"));

		// Segunda lectura: si el cacho no se hubiera invalidado devolveria el turno viejo
		// (LUNES). Al estar invalidado, consulta la BD y devuelve el turno nuevo (MIERCOLES).
		mockMvc.perform(get("/api/businesses/{id}", businessCache.getId())
						.header("Authorization", bearer(owner)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.shifts", hasSize(1)))
				.andExpect(jsonPath("$.shifts[0].dayOfWeek").value("WEDNESDAY"));
	}

	private String shiftBody(String day1, String start1, String end1,
							 String day2, String start2, String end2) {
		String second = day2 == null ? ""
				: ",{\"dayOfWeek\":\"" + day2 + "\",\"startTime\":\"" + start2
				+ "\",\"endTime\":\"" + end2 + "\"}";
		return """
				{"name":"Studio Horas","address":"C/ Mayor 1","phone":"910000000",
				 "category":"Peluquería","openingHours":"09:00-20:00",
				 "slotStepMinutes":15,"appointmentMarginMinutes":0,
				 "shifts":[{"dayOfWeek":"%s","startTime":"%s","endTime":"%s"}%s]}
				""".formatted(day1, start1, end1, second);
	}

	private String bearer(User user) {
		return "Bearer " + jwtService.generateToken(user.getEmail());
	}

}
