package com.dani.bookit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifica que una base de datos vacía queda correctamente definida por las
 * migraciones de Flyway y que Hibernate en modo validate acepta ese esquema.
 *
 * El arranque del contexto ya implica que validate ha pasado; además comprobamos
 * que la V1 quedó registrada como aplicada y que las tablas existen.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@Testcontainers
class FlywaySchemaValidationTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void flywayAppliesBaselineAndHibernateValidatesIt() {
		Integer appliedV1 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '1' and success = true",
				Integer.class);
		assertThat(appliedV1).isEqualTo(1);

		Integer appliedV2 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '2' and success = true",
				Integer.class);
		assertThat(appliedV2).isEqualTo(1);

		Integer appliedV3 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '3' and success = true",
				Integer.class);
		assertThat(appliedV3).isEqualTo(1);

		Integer appliedV4 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '4' and success = true",
				Integer.class);
		assertThat(appliedV4).isEqualTo(1);

		Integer appliedV5 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '5' and success = true",
				Integer.class);
		assertThat(appliedV5).isEqualTo(1);

		Integer appliedV6 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '6' and success = true",
				Integer.class);
		assertThat(appliedV6).isEqualTo(1);

		Integer appliedV7 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '7' and success = true",
				Integer.class);
		assertThat(appliedV7).isEqualTo(1);

		Integer appliedV8 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '8' and success = true",
				Integer.class);
		assertThat(appliedV8).isEqualTo(1);

		Integer appliedV9 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '9' and success = true",
				Integer.class);
		assertThat(appliedV9).isEqualTo(1);

		Integer appliedV10 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '10' and success = true",
				Integer.class);
		assertThat(appliedV10).isEqualTo(1);

		Integer appliedV11 = jdbcTemplate.queryForObject(
				"select count(*) from flyway_schema_history where version = '11' and success = true",
				Integer.class);
		assertThat(appliedV11).isEqualTo(1);

		Integer businessShiftCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint where conname = 'ck_business_schedule_range'",
				Integer.class);
		assertThat(businessShiftCheck).as("business shifts require end after start").isEqualTo(1);

		Integer businessShiftDayCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint where conname = 'ck_business_schedule_day'",
				Integer.class);
		assertThat(businessShiftDayCheck).as("business shifts restrict day of week").isEqualTo(1);

		Integer marginColumn = jdbcTemplate.queryForObject(
				"select count(*) from information_schema.columns "
						+ "where table_name = 'business' and column_name = 'appointment_margin_minutes' "
						+ "and is_nullable = 'NO'",
				Integer.class);
		assertThat(marginColumn).as("business.appointment_margin_minutes should exist and be NOT NULL").isEqualTo(1);

		Integer marginCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint "
						+ "where conname = 'ck_business_appointment_margin_minutes'",
				Integer.class);
		assertThat(marginCheck).as("check on appointment_margin_minutes").isEqualTo(1);

		for (String column : new String[]{"service_name", "service_duration_minutes", "service_price"}) {
			Integer snapshotColumn = jdbcTemplate.queryForObject(
					"select count(*) from information_schema.columns "
							+ "where table_name = 'appointments' and column_name = ?",
					Integer.class, column);
			assertThat(snapshotColumn).as("appointments.%s should exist", column).isEqualTo(1);
		}

		Integer clientNullable = jdbcTemplate.queryForObject(
				"select count(*) from information_schema.columns "
						+ "where table_name = 'appointments' and column_name = 'client_id' "
						+ "and is_nullable = 'YES'",
				Integer.class);
		assertThat(clientNullable).as("appointments.client_id should stay nullable").isEqualTo(1);

		for (String column : new String[]{"guest_name", "guest_phone", "guest_email",
				"privacy_consent_at"}) {
			Integer guestColumn = jdbcTemplate.queryForObject(
					"select count(*) from information_schema.columns "
							+ "where table_name = 'appointments' and column_name = ? and is_nullable = 'YES'",
					Integer.class, column);
			assertThat(guestColumn).as("appointments.%s should exist and be nullable", column)
					.isEqualTo(1);
		}

		Integer guestCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint "
						+ "where conrelid = 'appointments'::regclass and contype = 'c' "
						+ "and conname = 'ck_appointments_client_or_guest'",
				Integer.class);
		assertThat(guestCheck).as("appointments should require client or guest name+phone").isEqualTo(1);

		Integer indexExists = jdbcTemplate.queryForObject(
				"select count(*) from pg_indexes where indexname = 'idx_appointments_employee_datetime'",
				Integer.class);
		assertThat(indexExists).as("index on appointments(employee_id, appointment_datetime)").isEqualTo(1);

		Integer slotStepColumn = jdbcTemplate.queryForObject(
				"select count(*) from information_schema.columns "
						+ "where table_name = 'business' and column_name = 'slot_step_minutes'",
				Integer.class);
		assertThat(slotStepColumn).as("business.slot_step_minutes should exist").isEqualTo(1);

		Integer slotStepCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint where conname = 'ck_business_slot_step_minutes'",
				Integer.class);
		assertThat(slotStepCheck).as("check on slot_step_minutes").isEqualTo(1);

		Integer slugColumn = jdbcTemplate.queryForObject(
				"select count(*) from information_schema.columns "
						+ "where table_name = 'business' and column_name = 'slug' "
						+ "and is_nullable = 'NO' and character_maximum_length = 80",
				Integer.class);
		assertThat(slugColumn).as("business.slug should exist, be NOT NULL and allow 80 chars").isEqualTo(1);

		Integer slugUnique = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint "
						+ "where conrelid = 'business'::regclass and contype = 'u' "
						+ "and pg_get_constraintdef(oid) = 'UNIQUE (slug)'",
				Integer.class);
		assertThat(slugUnique).as("business.slug should be unique").isEqualTo(1);

		Integer durationCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint "
						+ "where conrelid = 'services'::regclass and contype = 'c' "
						+ "and pg_get_constraintdef(oid) = 'CHECK ((duration >= 5))'",
				Integer.class);
		assertThat(durationCheck).as("services.duration should require at least 5 minutes").isEqualTo(1);

		Integer oldDurationCheck = jdbcTemplate.queryForObject(
				"select count(*) from pg_constraint "
						+ "where conrelid = 'services'::regclass and contype = 'c' "
						+ "and pg_get_constraintdef(oid) like '%duration >= 30%'",
				Integer.class);
		assertThat(oldDurationCheck).as("old duration >= 30 check should be gone").isZero();

		for (String table : new String[]{"appointments", "business", "business_schedule", "employees",
				"employee_schedule", "reviews", "service_employees", "services", "time_off", "users"}) {
			Integer exists = jdbcTemplate.queryForObject(
					"select count(*) from information_schema.tables where table_name = ?",
					Integer.class, table);
			assertThat(exists).as("table %s should exist", table).isEqualTo(1);
		}
	}

}
