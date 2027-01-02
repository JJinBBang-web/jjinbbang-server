package com.jjinbbang.server.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.jjinbbang.server.global.security.TokenProperties;

@Testcontainers
@DisplayName("리프레시 토큰 Redis 보관소")
class RedisRefreshTokenRepositoryTest extends RefreshTokenRepositoryContract {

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

	@Override
	RefreshTokenRepository repository(TokenProperties properties) {
		redis.delete(redis.keys("auth:*"));
		return new RedisRefreshTokenRepository(redis, properties);
	}

	@Test
	@DisplayName("로그인 정보는 30일 뒤 만료되고 토큰 원문은 남기지 않는다")
	void createStoresOnlyHashWithExpiry() {
		// when
		String token = repository.create(7L);

		// then
		String sessionKey = redis.keys("auth:session:*").iterator().next();
		assertThat(redis.getExpire(sessionKey)).isBetween(TTL.minusMinutes(1).toSeconds(), TTL.toSeconds());
		assertThat(redis.opsForHash().values(sessionKey)).doesNotContain(token).contains("7");
	}

	@Test
	@DisplayName("토큰을 교체하면 유효 시간을 다시 시작한다")
	void rotateRestartsExpiry() {
		// given
		String token = repository.create(7L);
		String sessionKey = redis.keys("auth:session:*").iterator().next();
		redis.expire(sessionKey, Duration.ofMinutes(1));

		// when
		repository.rotate(token);

		// then
		assertThat(redis.getExpire(sessionKey)).isGreaterThan(TTL.minusMinutes(1).toSeconds());
	}
}
