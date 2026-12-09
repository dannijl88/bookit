package com.dani.bookit;

import com.dani.bookit.entities.Business;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.User;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.UserRepository;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comprueba el contrato real del enlace público: sin token, por slug y con
 * 404 para negocios inactivos. Es una prueba con base de datos real porque
 * también valida que la V6 deja business.slug como columna NOT NULL.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@AutoConfigureMockMvc
@Testcontainers
class PublicBusinessControllerTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private BusinessRepository businessRepository;
	@Autowired
	private UserRepository userRepository;

	private User owner;

	@BeforeEach
	void setUp() {
		businessRepository.deleteAll();
		userRepository.deleteAll();
		owner = userRepository.save(new User(null, "Owner", "owner@slug.com", "secret",
				"600000000", Role.BUSINESS_OWNER));
	}

	@Test
	void getBySlug_returnsActiveBusinessWithoutAuthentication() throws Exception {
		businessRepository.save(business("Peluquería Ñandú", "peluqueria-nandu", true));

		mockMvc.perform(get("/api/public/businesses/peluqueria-nandu"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.slug").value("peluqueria-nandu"))
				.andExpect(jsonPath("$.name").value("Peluquería Ñandú"));
	}

	@Test
	void getBySlug_returns404WhenBusinessIsInactive() throws Exception {
		businessRepository.save(business("Cerrado", "cerrado", false));

		mockMvc.perform(get("/api/public/businesses/cerrado"))
				.andExpect(status().isNotFound());
	}

	@Test
	void getBySlug_returns404WhenSlugDoesNotExist() throws Exception {
		mockMvc.perform(get("/api/public/businesses/no-existe"))
				.andExpect(status().isNotFound());
	}

	@Test
	void getById_keepsWorkingForOldLinks() throws Exception {
		Business business = businessRepository.save(business("Activo", "activo", true));

		mockMvc.perform(get("/api/businesses/" + business.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.slug").value("activo"));
	}

	private Business business(String name, String slug, boolean active) {
		return new Business(null, name, "Calle Mayor 1", "910000000", "Peluquería",
				"09:00-20:00", null, active, owner, slug);
	}

}
