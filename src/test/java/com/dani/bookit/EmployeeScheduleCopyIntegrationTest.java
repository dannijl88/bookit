package com.dani.bookit;

import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Employee;
import com.dani.bookit.entities.EmployeeSchedule;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.User;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.EmployeeRepository;
import com.dani.bookit.repositories.EmployeeScheduleRepository;
import com.dani.bookit.repositories.ServiceEmployeeRepository;
import com.dani.bookit.repositories.ServiceOfferingRepository;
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

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Copia de un dia del horario semanal a otros dias: atomica, con confirmacion
 * de sobrescritura y sin tocar dias no seleccionados.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true",
        "spring.flyway.baseline-on-migrate=true",
        "spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class EmployeeScheduleCopyIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private EmployeeScheduleRepository employeeScheduleRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private ServiceEmployeeRepository serviceEmployeeRepository;
    @Autowired
    private ServiceOfferingRepository serviceOfferingRepository;
    @Autowired
    private BusinessRepository businessRepository;
    @Autowired
    private UserRepository userRepository;

    private User owner;
    private User otherOwner;
    private User client;
    private Business business;
    private Employee employee;

    @BeforeEach
    void setUp() {
        employeeScheduleRepository.deleteAll();
        serviceEmployeeRepository.deleteAll();
        serviceOfferingRepository.deleteAll();
        employeeRepository.deleteAll();
        businessRepository.deleteAll();
        userRepository.deleteAll();

        owner = userRepository.save(new User(null, "Owner", "owner@copy.test", "x",
                "600000000", Role.BUSINESS_OWNER));
        otherOwner = userRepository.save(new User(null, "Other", "other@copy.test", "x",
                "600000001", Role.BUSINESS_OWNER));
        client = userRepository.save(new User(null, "Client", "client@copy.test", "x",
                "600000002", Role.CLIENT));
        business = businessRepository.save(new Business(null, "Studio Copia", "C/ Mayor 1",
                "910000000", "Peluquería", "09:00-20:00", 30, true, owner, "studio-copia"));
        employee = employeeRepository.save(new Employee(null, "Ana", true, business, null));
    }

    @Test
    void copiesDayToSeveralDaysWithoutTouchingOtherDays() throws Exception {
        seed(DayOfWeek.MONDAY, 9, 0, 14, 0);
        seed(DayOfWeek.MONDAY, 16, 0, 20, 0);
        seed(DayOfWeek.THURSDAY, 10, 0, 12, 0);

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDay":"MONDAY","targetDays":["TUESDAY","WEDNESDAY"],
                                 "overwrite":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)));

        assertThat(shiftsOf(DayOfWeek.MONDAY)).hasSize(2);
        assertThat(shiftsOf(DayOfWeek.TUESDAY)).hasSize(2);
        assertThat(shiftsOf(DayOfWeek.WEDNESDAY)).hasSize(2);
        assertThat(shiftsOf(DayOfWeek.THURSDAY)).hasSize(1);
        assertThat(shiftsOf(DayOfWeek.FRIDAY)).isEmpty();
        assertThat(shiftsOf(DayOfWeek.WEDNESDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("09:00-14:00", "16:00-20:00");
    }

    @Test
    void requiresConfirmationBeforeOverwritingAndThenReplacesOnlyTargets() throws Exception {
        seed(DayOfWeek.MONDAY, 9, 0, 14, 0);
        seed(DayOfWeek.TUESDAY, 10, 0, 12, 0);
        seed(DayOfWeek.THURSDAY, 10, 0, 12, 0);

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDay":"MONDAY","targetDays":["TUESDAY","FRIDAY"],
                                 "overwrite":false}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_OVERWRITE_REQUIRED"));

        // Nada se ha modificado: Tuesday conserva su turno y Friday sigue vacio.
        assertThat(shiftsOf(DayOfWeek.TUESDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("10:00-12:00");
        assertThat(shiftsOf(DayOfWeek.FRIDAY)).isEmpty();

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDay":"MONDAY","targetDays":["TUESDAY","FRIDAY"],
                                 "overwrite":true}
                                """))
                .andExpect(status().isOk());

        assertThat(shiftsOf(DayOfWeek.MONDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("09:00-14:00");
        assertThat(shiftsOf(DayOfWeek.TUESDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("09:00-14:00");
        assertThat(shiftsOf(DayOfWeek.FRIDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("09:00-14:00");
        assertThat(shiftsOf(DayOfWeek.THURSDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("10:00-12:00");
    }

    @Test
    void rejectsInvalidCopyWithoutPartialChanges() throws Exception {
        seed(DayOfWeek.MONDAY, 9, 0, 14, 0);
        seed(DayOfWeek.TUESDAY, 10, 0, 12, 0);

        // El dia origen no puede ser destino.
        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDay":"MONDAY","targetDays":["MONDAY"],"overwrite":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SCHEDULE_COPY"));

        // Destinos repetidos.
        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDay":"MONDAY","targetDays":["WEDNESDAY","WEDNESDAY"],
                                 "overwrite":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SCHEDULE_COPY"));

        // Un dia origen sin turnos falla sin tocar los dias destino.
        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceDay":"SUNDAY","targetDays":["TUESDAY","FRIDAY"],
                                 "overwrite":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SOURCE_DAY_EMPTY"));

        assertThat(shiftsOf(DayOfWeek.TUESDAY))
                .extracting(s -> s.getStartTime() + "-" + s.getEndTime())
                .containsExactly("10:00-12:00");
        assertThat(shiftsOf(DayOfWeek.WEDNESDAY)).isEmpty();
        assertThat(shiftsOf(DayOfWeek.FRIDAY)).isEmpty();
    }

    @Test
    void enforcesOwnershipAndOwnerRole() throws Exception {
        seed(DayOfWeek.MONDAY, 9, 0, 14, 0);
        String body = """
                {"sourceDay":"MONDAY","targetDays":["TUESDAY"],"overwrite":false}
                """;

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(otherOwner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", employee.getId().toString())
                        .header("Authorization", bearer(client))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        assertThat(shiftsOf(DayOfWeek.TUESDAY)).isEmpty();
    }

    @Test
    void rejectsCopyFromEmployeeOfAnotherBusiness() throws Exception {
        seed(DayOfWeek.MONDAY, 9, 0, 14, 0);
        // Empleado del otro negocio: el origen no pertenece al dueno autenticado.
        Employee otherEmployee = employeeRepository.save(
                new Employee(null, "Luis", true, businessRepository.save(
                        new Business(null, "Otro Negocio", "C/ Otra 1", "910000003",
                                "Peluquería", "09:00-20:00", 30, true, otherOwner, "otro-negocio")),
                        null));
        String body = """
                {"sourceDay":"MONDAY","targetDays":["TUESDAY"],"overwrite":false}
                """;

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", otherEmployee.getId().toString())
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        assertThat(shiftsOf(DayOfWeek.TUESDAY)).isEmpty();
    }

    @Test
    void rejectsCopyWhenEmployeeDoesNotExist() throws Exception {
        seed(DayOfWeek.MONDAY, 9, 0, 14, 0);
        String body = """
                {"sourceDay":"MONDAY","targetDays":["TUESDAY"],"overwrite":false}
                """;

        mockMvc.perform(post("/api/schedules/copy")
                        .param("employeeId", "999999")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));

        assertThat(shiftsOf(DayOfWeek.TUESDAY)).isEmpty();
    }

    private void seed(DayOfWeek day, int startHour, int startMinute,
                      int endHour, int endMinute) {
        EmployeeSchedule schedule = new EmployeeSchedule();
        schedule.setEmployee(employee);
        schedule.setDayOfWeek(day);
        schedule.setStartTime(LocalTime.of(startHour, startMinute));
        schedule.setEndTime(LocalTime.of(endHour, endMinute));
        employeeScheduleRepository.save(schedule);
    }

    private List<EmployeeSchedule> shiftsOf(DayOfWeek day) {
        return employeeScheduleRepository.findByEmployeeAndDayOfWeek(employee, day).stream()
                .sorted((a, b) -> a.getStartTime().compareTo(b.getStartTime()))
                .toList();
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user.getEmail());
    }

}
