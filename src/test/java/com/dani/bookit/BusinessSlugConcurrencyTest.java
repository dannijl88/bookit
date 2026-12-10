package com.dani.bookit;

import com.dani.bookit.dto.BusinessRequestDto;
import com.dani.bookit.dto.BusinessResponseDto;
import com.dani.bookit.entities.Role;
import com.dani.bookit.entities.User;
import com.dani.bookit.exceptions.ResourceAlreadyInUseException;
import com.dani.bookit.repositories.BusinessRepository;
import com.dani.bookit.repositories.UserRepository;
import com.dani.bookit.services.BusinessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Simula la carrera real: dos altas simultaneas con el mismo nombre generan el
 * mismo slug. Una debe ganar y la otra debe terminar en un conflicto limpio
 * (409), nunca en un 500.
 */
@SpringBootTest(properties = {
		"spring.jpa.hibernate.ddl-auto=validate",
		"spring.flyway.enabled=true",
		"spring.flyway.baseline-on-migrate=true",
		"spring.flyway.baseline-version=1"
})
@Testcontainers
class BusinessSlugConcurrencyTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

	@Autowired
	private BusinessService businessService;
	@Autowired
	private BusinessRepository businessRepository;
	@Autowired
	private UserRepository userRepository;

	private User owner;

	@BeforeEach
	void setUp() {
		businessRepository.deleteAll();
		userRepository.deleteAll();
		owner = userRepository.save(new User(null, "Owner", "owner@concurrent.test", "x",
				"600000000", Role.BUSINESS_OWNER));
	}

	@Test
	void concurrentCreationsWithSameNameFinishWithOneSuccessAndOneConflict() throws Exception {

		BusinessRequestDto dto = new BusinessRequestDto("Barbería Concurrencia", "C/ Mayor 1",
				"910000000", "Barbería", "09:00-20:00", 30, null);

		int threads = 2;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<BusinessResponseDto>> futures = new ArrayList<>();

		for (int i = 0; i < threads; i++) {
			futures.add(pool.submit(() -> {
				ready.countDown();
				start.await();
				return businessService.create(dto, owner.getId());
			}));
		}

		assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
		start.countDown();

		int successes = 0;
		int conflicts = 0;
		List<Throwable> unexpected = new ArrayList<>();

		for (Future<BusinessResponseDto> future : futures) {
			try {
				future.get(30, TimeUnit.SECONDS);
				successes++;
			} catch (ExecutionException ex) {
				Throwable cause = ex.getCause();
				if (cause instanceof ResourceAlreadyInUseException
						|| cause instanceof DataIntegrityViolationException) {
					conflicts++;
				} else {
					unexpected.add(cause);
				}
			}
		}

		pool.shutdownNow();

		assertThat(unexpected)
				.as("la carrera no debe producir un error inesperado (500)")
				.isEmpty();
		assertThat(successes).isEqualTo(1);
		assertThat(conflicts).isEqualTo(1);
		assertThat(businessRepository.findAll()).hasSize(1);
		assertThat(businessRepository.findAll().get(0).getSlug()).isEqualTo("barberia-concurrencia");
	}

}
