package com.jjinbbang.server.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.jjinbbang.server.domain.auth.type.ClientType;
import com.jjinbbang.server.domain.user.type.Provider;

import tools.jackson.databind.json.JsonMapper;

@Testcontainers
@DisplayName("가입용 임시 토큰 보관소")
class SignupTokenRepositoryTest {

	private static final PendingSignup SIGNUP = new PendingSignup(Provider.KAKAO, "123", null, ClientType.APP);

	@Container
	static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);

	private static LettuceConnectionFactory connectionFactory;
	private static StringRedisTemplate redis;

	@BeforeAll
	static void connect() {
		connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
		connectionFactory.afterPropertiesSet();
		connectionFactory.start();
		redis = new StringRedisTemplate(connectionFactory);
	}

	@AfterAll
	static void disconnect() {
		connectionFactory.destroy();
	}

	@Test
	@DisplayName("메모리: 토큰은 한 번만 쓸 수 있고 10분 뒤 만료된다")
	void memory() {
		// given
		Clock clock = mock(Clock.class);
		Instant start = Instant.parse("2026-01-01T00:00:00Z");
		given(clock.instant()).willReturn(start);
		SignupTokenRepository repository = new InMemorySignupTokenRepository(clock);

		// when & then
		assertSingleUse(repository);
		String token = repository.create(SIGNUP);
		given(clock.instant()).willReturn(start.plus(Duration.ofMinutes(10)));
		assertThat(repository.consume(token)).isEmpty();
	}

	@Test
	@DisplayName("Redis: 토큰은 한 번만 쓸 수 있고 10분 뒤 만료되도록 저장한다")
	void redis() {
		// given
		SignupTokenRepository repository = new RedisSignupTokenRepository(redis, JsonMapper.builder().build());

		// when & then
		assertSingleUse(repository);
		String token = repository.create(SIGNUP);
		assertThat(redis.getExpire("auth:signup:" + token)).isBetween(590L, 600L);
	}

	private static void assertSingleUse(SignupTokenRepository repository) {
		String token = repository.create(SIGNUP);
		assertThat(repository.consume("unknown")).isEmpty();
		assertThat(repository.consume(token)).contains(SIGNUP);
		assertThat(repository.consume(token)).isEmpty();
	}
}
