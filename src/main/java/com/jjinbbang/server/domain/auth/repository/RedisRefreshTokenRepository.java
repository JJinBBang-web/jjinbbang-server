package com.jjinbbang.server.domain.auth.repository;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation.Status;
import com.jjinbbang.server.global.security.TokenProperties;

import lombok.RequiredArgsConstructor;

/**
 * 서버를 재시작하거나 여러 대로 늘려도 로그인이 유지된다. 배포 환경에서 쓴다.
 *
 * <p>토큰은 해시만 보관한다. 교체 직후에만 새 토큰 원문이 {@code refreshTokenGrace} 동안 남는다.
 */
@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.token", name = "store", havingValue = "redis")
public class RedisRefreshTokenRepository implements RefreshTokenRepository {

	private static final String SESSION_KEY = "auth:session:";
	private static final String ROTATION_KEY = "auth:rotation:";
	private static final String CURRENT = "current";
	private static final String PREVIOUS = "previous";

	@SuppressWarnings("rawtypes")
	private static final RedisScript<List> ROTATE =
		RedisScript.of(new ClassPathResource("redis/rotate-refresh-token.lua"), List.class);
	@SuppressWarnings("rawtypes")
	private static final RedisScript<List> CREATE = RedisScript.of("""
		redis.call('HSET', KEYS[1], 'userId', ARGV[1], 'current', ARGV[2])
		redis.call('PEXPIRE', KEYS[1], ARGV[3])
		return {}
		""", List.class);

	private final StringRedisTemplate redis;
	private final TokenProperties properties;

	@Override
	public String create(Long userId) {
		RefreshToken token = RefreshToken.create();
		redis.execute(CREATE, List.of(SESSION_KEY + token.sessionId()),
			userId.toString(), token.hash(), millis(properties.refreshTokenTtl()));
		return token.value();
	}

	@Override
	public RefreshTokenRotation rotate(String value) {
		Optional<RefreshToken> parsed = RefreshToken.parse(value);
		if (parsed.isEmpty()) {
			return RefreshTokenRotation.failed(Status.NOT_FOUND);
		}
		RefreshToken token = parsed.get();
		RefreshToken next = token.next();
		List<?> result = redis.execute(ROTATE, keys(token),
			token.hash(), next.hash(), next.value(),
			millis(properties.refreshTokenTtl()), millis(properties.refreshTokenGrace()));

		Status status = Status.valueOf((String) result.get(0));
		if (status != Status.ROTATED) {
			return RefreshTokenRotation.failed(status);
		}
		return new RefreshTokenRotation(status, Long.valueOf((String) result.get(1)), (String) result.get(2));
	}

	@Override
	public void delete(String value) {
		RefreshToken.parse(value).ifPresent(token -> {
			String hash = token.hash();
			if (hash.equals(redis.opsForHash().get(SESSION_KEY + token.sessionId(), CURRENT))
				|| hash.equals(redis.opsForHash().get(ROTATION_KEY + token.sessionId(), PREVIOUS))) {
				redis.delete(keys(token));
			}
		});
	}

	private static List<String> keys(RefreshToken token) {
		return List.of(SESSION_KEY + token.sessionId(), ROTATION_KEY + token.sessionId());
	}

	private static String millis(Duration value) {
		return Long.toString(value.toMillis());
	}
}
