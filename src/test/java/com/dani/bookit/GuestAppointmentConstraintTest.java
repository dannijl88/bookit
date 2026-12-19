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
import com.dani.bookit.repositories.ServiceOfferingRepository;
import com.dani.bookit.repositories.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Comprueba el check real de V7 sobre PostgreSQL: una cita debe tener cliente
 * o, si es de invitado, nombre y telefono. Ademas valida que el telefono del
 * invitado se guarda normalizado y que el consentimiento es nullable.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@Testcontainers
class GuestAppointmentConstraintTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	@Autowired
	private AppointmentRepository appointmentRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private BusinessRepository businessRepository;
	@Autowired
	private EmployeeRepository employeeRepository;
	@Autowired
	private ServiceOfferingRepository serviceOfferingRepository;

	private Employee employee;
	private ServiceOffering service;

	@BeforeEach
	void setUp() {
		appointmentRepository.deleteAll();
		serviceOfferingRepository.deleteAll();
		employeeRepository.deleteAll();
		businessRepository.deleteAll();
		userRepository.deleteAll();

		User owner = userRepository.save(new User(null, "Owner", "owner@guest.test", "x",
				"600000000", Role.BUSINESS_OWNER));
		Business business = businessRepository.save(new Business(null, "Demo", "C/ Mayor 1",
				"910000000", "Peluquería", "09:00-20:00", 30, true, owner, "demo-guest"));
		employee = employeeRepository.save(new Employee(null, "Ana", true, business, null));
		service = serviceOfferingRepository.save(
				new ServiceOffering(null, "Corte", "Corte clásico", 20.0, 60, true, business));
	}

	@Test
	void guestAppointmentWithNameAndPhoneIsAccepted() {

		Appointment saved = appointmentRepository.saveAndFlush(
				appointment(null, "Invitada", "+34 600-222-333", null));

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getGuestPhone()).isEqualTo("+34600222333");
		assertThat(saved.getPrivacyConsentAt()).isNull();
	}

	@Test
	void guestPhoneIsStoredNormalized() {

		Appointment saved = appointmentRepository.saveAndFlush(
				appointment(null, "Invitada", "+34 600-222-333", null));

		Appointment reloaded = appointmentRepository.findById(saved.getId()).orElseThrow();

		assertThat(reloaded.getGuestPhone()).isEqualTo("+34600222333");
	}

	@Test
	void guestAppointmentWithoutPhoneIsRejected() {

		assertThatThrownBy(() -> appointmentRepository.saveAndFlush(
				appointment(null, "Invitada", null, null)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void appointmentWithoutClientOrGuestIsRejected() {

		assertThatThrownBy(() -> appointmentRepository.saveAndFlush(
				appointment(null, null, null, null)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void clientAppointmentWithoutGuestDataIsAccepted() {

		User client = userRepository.save(new User(null, "Client", "client@guest.test", "x",
				"600111111", Role.CLIENT));

		Appointment saved = appointmentRepository.saveAndFlush(
				appointment(client, null, null, null));

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getClient().getId()).isEqualTo(client.getId());
		assertThat(saved.getContactName()).isEqualTo("Client");
	}

	private Appointment appointment(User client, String guestName, String guestPhone, String guestEmail) {

		Appointment appointment = new Appointment();
		appointment.setAppointmentDatetime(LocalDateTime.of(2030, 1, 1, 10, 0));
		appointment.setStatus(Status.PENDING);
		appointment.setClient(client);
		appointment.setGuestName(guestName);
		appointment.setGuestPhone(guestPhone);
		appointment.setGuestEmail(guestEmail);
		appointment.setEmployee(employee);
		appointment.setServiceOffering(service);
		return appointment;
	}

}
