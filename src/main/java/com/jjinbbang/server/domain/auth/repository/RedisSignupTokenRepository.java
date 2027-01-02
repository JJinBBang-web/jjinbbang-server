package com.jjinbbang.server.domain.auth.repository;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.token", name = "store", havingValue = "redis")
public class RedisSignupTokenRepository implements SignupTokenRepository {

	private static final String KEY = "auth:signup:";

	private final StringRedisTemplate redis;
	private final ObjectMapper objectMapper;

	@Override
	public String create(PendingSignup signup) {
		String token = RandomToken.ofBytes(TOKEN_BYTES);
		redis.opsForValue().set(KEY + token, objectMapper.writeValueAsString(signup), TTL);
		return token;
	}

	@Override
	public Optional<PendingSignup> consume(String token) {
		return Optional.ofNullable(redis.opsForValue().getAndDelete(KEY + token))
			.map(value -> objectMapper.readValue(value, PendingSignup.class));
	}
}
