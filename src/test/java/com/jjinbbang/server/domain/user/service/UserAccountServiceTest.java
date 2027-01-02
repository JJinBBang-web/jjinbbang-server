package com.jjinbbang.server.domain.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
import org.springframework.transaction.support.TransactionTemplate;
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

	@Autowired
	TransactionTemplate transaction;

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

	@Test
	@DisplayName("필수 약관 동의가 끝나지 않은 기존 회원은 이번 요청의 동의를 저장한다")
	void savesAgreementsOfIncompleteMember() {
		// given
		Long userId = insertUser();
		insertAgreement(userId, AgreementType.AGE_14, false);
		insertAgreement(userId, AgreementType.MARKETING, true);

		// when
		Long signedUp = userAccountService.signUp(Provider.KAKAO, "123", null, ALL_REQUIRED);

		// then
		assertThat(signedUp).isEqualTo(userId);
		assertThat(agreements()).isEqualTo(Map.of(
			"AGE_14", true, "TERMS_OF_SERVICE", true, "PRIVACY_POLICY", true, "MARKETING", false));
	}

	@Test
	@DisplayName("기존 회원의 다른 요청이 먼저 동의를 마치면, 기다리던 요청은 그 기록을 덮어쓰지 않는다")
	void waitsForEarlierAgreement() throws Exception {
		// given
		Long userId = insertUser();
		for (AgreementType type : AgreementType.values()) {
			insertAgreement(userId, type, false);
		}
		Map<AgreementType, Boolean> withMarketing = new EnumMap<>(ALL_REQUIRED);
		withMarketing.put(AgreementType.MARKETING, true);

		try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
			// when: 먼저 온 요청이 커밋하기 전에 나중 요청을 시작한다
			Future<Long> later = transaction.execute(status -> {
				userAccountService.signUp(Provider.KAKAO, "123", null, withMarketing);
				Future<Long> future = executor.submit(
					() -> userAccountService.signUp(Provider.KAKAO, "123", null, ALL_REQUIRED));
				assertThatThrownBy(() -> future.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
				return future;
			});

			// then
			assertThat(later.get(10, TimeUnit.SECONDS)).isEqualTo(userId);
			assertThat(agreements()).hasSize(4).containsEntry("MARKETING", true);
		}
	}

	private Long insertUser() {
		jdbcTemplate.update(
			"INSERT INTO users (provider, provider_id, verification_status) VALUES ('KAKAO', '123', 'UNVERIFIED')");
		return jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
	}

	private void insertAgreement(Long userId, AgreementType type, boolean agreed) {
		jdbcTemplate.update("INSERT INTO user_agreements (user_id, type, agreed, agreed_at) VALUES (?, ?, ?, NOW(6))",
			userId, type.name(), agreed);
	}

	private Map<String, Boolean> agreements() {
		return jdbcTemplate.queryForList("SELECT type, agreed FROM user_agreements").stream()
			.collect(Collectors.toMap(row -> (String) row.get("type"), row -> (Boolean) row.get("agreed")));
	}
}
