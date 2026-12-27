package com.jjinbbang.server.domain.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.jjinbbang.server.domain.user.exception.UserErrorCode;
import com.jjinbbang.server.domain.user.type.AgreementType;
import com.jjinbbang.server.domain.user.type.Provider;
import com.jjinbbang.server.global.error.BusinessException;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@DisplayName("소셜 계정 회원 가입")
class UserAccountServiceTest {

	private static final int THREADS = 4;
	private static final Map<AgreementType, Boolean> ALL_REQUIRED = AgreementType.REQUIRED.stream()
		.collect(Collectors.toMap(type -> type, type -> true));

	@Container
	@ServiceConnection
	static final MySQLContainer mysql = new MySQLContainer(DockerImageName.parse("mysql:8.4"));

	@Autowired
	UserAccountService userAccountService;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		jdbcTemplate.update("DELETE FROM user_agreements");
		jdbcTemplate.update("DELETE FROM users");
	}

	@Test
	@DisplayName("필수 약관이 빠지면 어디서 부르든 회원을 만들지 않는다")
	void requiresAgreements() {
		assertThatThrownBy(() -> userAccountService.signUp(Provider.KAKAO, "123", null, Map.of()))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(UserErrorCode.REQUIRED_AGREEMENT_MISSING));
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
	}

	@Test
	@DisplayName("같은 계정으로 동시에 가입해도 모두 성공하고 회원은 한 명만 만든다")
	void concurrentSignUp() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(THREADS)) {
			for (int round = 0; round < 10; round++) {
				// given
				String providerId = "concurrent-" + round;
				CyclicBarrier start = new CyclicBarrier(THREADS);
				Callable<Long> signUp = () -> {
					start.await();
					return userAccountService.signUp(Provider.KAKAO, providerId, null, ALL_REQUIRED);
				};

				// when
				List<Future<Long>> futures = executor.invokeAll(
					IntStream.range(0, THREADS).mapToObj(i -> signUp).toList());

				// then
				Set<Long> userIds = new HashSet<>();
				for (Future<Long> future : futures) {
					userIds.add(future.get());
				}
				assertThat(userIds).hasSize(1);
				assertThat(userAccountService.findLoginableUserId(Provider.KAKAO, providerId))
					.contains(userIds.iterator().next());
			}
		}
	}
}
