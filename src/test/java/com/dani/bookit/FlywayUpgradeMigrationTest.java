package com.dani.bookit;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Migraciones sobre una base con datos existentes en V9: comprueba que V10
 * rellena service_employees con todos los empleados del mismo negocio, que V11
 * crea business_schedule vacia sin tocar los datos legados (telefonos,
 * horario en texto, ajustes) y que los constraints nuevos rechazan datos
 * invalidos.
 */
@Testcontainers
class FlywayUpgradeMigrationTest {

	@Container
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	private JdbcTemplate seedLegacyData() {
		DriverManagerDataSource dataSource = new DriverManagerDataSource(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);

		Flyway.configure()
				.dataSource(dataSource)
				.target(MigrationVersion.fromVersion("9"))
				.load()
				.migrate();

		jdbc.update("insert into users (id, email, name, password, phone, role) values "
				+ "(1, 'owner1@legacy.test', 'Owner Uno', 'x', '600 ABC 111', 'BUSINESS_OWNER'), "
				+ "(2, 'owner2@legacy.test', 'Owner Dos', 'x', '910000002', 'BUSINESS_OWNER'), "
				+ "(3, 'client@legacy.test', 'Clienta', 'x', '612345678', 'CLIENT')");
		jdbc.update("insert into business (id, active, owner_id, address, category, name, opening_hours, phone, slug) values "
				+ "(1, true, 1, 'C/ Uno 1', 'Peluquería', 'Studio Uno', '09:00-18:00', '600 ABC 111', 'studio-uno'), "
				+ "(2, true, 2, 'C/ Dos 2', 'Barbería', 'Studio Dos', '10:00-20:00', '910000002', 'studio-dos')");
		jdbc.update("insert into employees (id, active, business_id, name) values "
				+ "(1, true, 1, 'Ana'), "
				+ "(2, false, 1, 'Baja'), "
				+ "(3, true, 2, 'Otro')");
		jdbc.update("insert into services (id, active, duration, price, business_id, description, name) values "
				+ "(1, true, 60, 30.0, 1, 'Corte', 'Corte'), "
				+ "(2, true, 30, 20.0, 1, 'Peinado', 'Peinado'), "
				+ "(3, true, 45, 25.0, 2, 'Afeitado', 'Afeitado')");
		jdbc.update("insert into appointments (id, appointment_datetime, client_id, employee_id, service_id, status, "
				+ "service_name, service_duration_minutes, service_price) "
				+ "values (1, '2030-01-15 10:00:00', 3, 1, 1, 'PENDING', 'Corte', 60, 30.0)");

		return jdbc;
	}

	@Test
	void migratesExistingDataWithoutBreakingLegacyValues() {
		JdbcTemplate jdbc = seedLegacyData();

		Flyway.configure()
				.dataSource(jdbc.getDataSource())
				.load()
				.migrate();

		Integer applied = jdbc.queryForObject(
				"select count(*) from flyway_schema_history where success = true and version in "
						+ "('1','2','3','4','5','6','7','8','9','10','11')",
				Integer.class);
		assertThat(applied).isEqualTo(11);

		// V10: cada servicio existente se asocia a todos los empleados de su negocio.
		List<String> pairs = jdbc.queryForList(
				"select service_id || ':' || employee_id from service_employees "
						+ "order by service_id, employee_id",
				String.class);
		assertThat(pairs).containsExactly("1:1", "1:2", "2:1", "2:2", "3:3");

		// V11: la tabla nueva nace vacía y el horario legado sigue siendo el respaldo.
		Integer shifts = jdbc.queryForObject("select count(*) from business_schedule", Integer.class);
		assertThat(shifts).isZero();
		assertThat(jdbc.queryForObject("select opening_hours from business where id = 1", String.class))
				.isEqualTo("09:00-18:00");
		assertThat(jdbc.queryForObject("select opening_hours from business where id = 2", String.class))
				.isEqualTo("10:00-20:00");

		// Los telefonos ya guardados no se migran ni se reinterpretan.
		assertThat(jdbc.queryForObject("select phone from business where id = 1", String.class))
				.isEqualTo("600 ABC 111");
		assertThat(jdbc.queryForObject("select phone from business where id = 2", String.class))
				.isEqualTo("910000002");
		assertThat(jdbc.queryForObject("select phone from users where id = 3", String.class))
				.isEqualTo("612345678");

		// Valores por defecto y datos existentes de otras migraciones se conservan.
		assertThat(jdbc.queryForObject("select slot_step_minutes from business where id = 1", Integer.class))
				.isEqualTo(15);
		assertThat(jdbc.queryForObject("select appointment_margin_minutes from business where id = 1", Integer.class))
				.isEqualTo(0);
		assertThat(jdbc.queryForObject("select slug from business where id = 1", String.class))
				.isEqualTo("studio-uno");
		assertThat(jdbc.queryForObject("select service_name from appointments where id = 1", String.class))
				.isEqualTo("Corte");
		assertThat(jdbc.queryForObject("select service_duration_minutes from appointments where id = 1", Integer.class))
				.isEqualTo(60);
		assertThat(jdbc.queryForObject("select service_price from appointments where id = 1", Double.class))
				.isEqualTo(30.0);

		// Los constraints de V11 aceptan turnos válidos y rechazan rangos invertidos.
		jdbc.update("insert into business_schedule (business_id, day_of_week, start_time, end_time) "
				+ "values (1, 'MONDAY', '09:00', '14:00')");
		assertThat(jdbc.queryForObject("select count(*) from business_schedule", Integer.class))
				.isEqualTo(1);
		assertThatThrownBy(() -> jdbc.update(
				"insert into business_schedule (business_id, day_of_week, start_time, end_time) "
						+ "values (1, 'TUESDAY', '18:00', '09:00')"))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

}
