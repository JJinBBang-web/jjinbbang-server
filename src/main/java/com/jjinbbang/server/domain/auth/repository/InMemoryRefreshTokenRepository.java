package com.jjinbbang.server.domain.auth.repository;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation.Status;
import com.jjinbbang.server.global.security.TokenProperties;

import lombok.extern.slf4j.Slf4j;

/** Redis 없이 쓰는 보관소. 서버를 재시작하면 로그인이 모두 풀리고, 서버가 여러 대면 쓸 수 없다. */
@Slf4j
@Repository
@ConditionalOnProperty(prefix = "app.token", name = "store", havingValue = "memory", matchIfMissing = true)
public class InMemoryRefreshTokenRepository implements RefreshTokenRepository {

	private final Map<String, Session> sessions = new ConcurrentHashMap<>();
	private final TokenProperties properties;
	private final Clock clock;

	@Autowired
	public InMemoryRefreshTokenRepository(TokenProperties properties) {
		this(properties, Clock.systemUTC());
		log.warn("로그인 정보를 메모리에 보관합니다. 서버를 재시작하면 모든 회원의 로그인이 풀립니다. "
			+ "배포 환경에서는 TOKEN_STORE=redis 를 사용하세요.");
	}

	InMemoryRefreshTokenRepository(TokenProperties properties, Clock clock) {
		this.properties = properties;
		this.clock = clock;
	}

	@Override
	public String create(Long userId) {
		Instant now = clock.instant();
		sessions.values().removeIf(session -> session.isExpired(now));

		RefreshToken token = RefreshToken.create();
		sessions.put(token.sessionId(),
			new Session(userId, token.hash(), now.plus(properties.refreshTokenTtl()), null));
		return token.value();
	}

	@Override
	public RefreshTokenRotation rotate(String value) {
		Optional<RefreshToken> parsed = RefreshToken.parse(value);
		if (parsed.isEmpty()) {
			return RefreshTokenRotation.failed(Status.NOT_FOUND);
		}
		RefreshToken token = parsed.get();
		AtomicReference<RefreshTokenRotation> result =
			new AtomicReference<>(RefreshTokenRotation.failed(Status.NOT_FOUND));

		// 같은 로그인의 확인과 교체는 한 번에 하나씩만 실행된다.
		sessions.computeIfPresent(token.sessionId(), (id, session) -> {
			Instant now = clock.instant();
			if (session.isExpired(now)) {
				return null;
			}
			if (session.currentHash().equals(token.hash())) {
				RefreshToken next = token.next();
				result.set(new RefreshTokenRotation(Status.ROTATED, session.userId(), next.value()));
				return new Session(session.userId(), next.hash(), now.plus(properties.refreshTokenTtl()),
					new Rotation(token.hash(), next.value(), now.plus(properties.refreshTokenGrace())));
			}
			if (session.acceptsPrevious(token, now)) {
				result.set(new RefreshTokenRotation(Status.ROTATED, session.userId(), session.last().next()));
				return session;
			}
			result.set(RefreshTokenRotation.failed(Status.REUSED));
			return null;
		});
		return result.get();
	}

	@Override
	public void delete(String value) {
		RefreshToken.parse(value).ifPresent(token ->
			sessions.computeIfPresent(token.sessionId(), (id, session) ->
				session.currentHash().equals(token.hash()) || session.acceptsPrevious(token, clock.instant())
					? null
					: session));
	}

	private record Session(Long userId, String currentHash, Instant expiresAt, Rotation last) {

		boolean isExpired(Instant now) {
			return !now.isBefore(expiresAt);
		}

		boolean acceptsPrevious(RefreshToken token, Instant now) {
			return last != null && now.isBefore(last.acceptedUntil()) && last.previousHash().equals(token.hash());
		}
	}

	/** 직전 교체 기록. 동시에 온 요청에 같은 새 토큰을 주는 데 쓴다. */
	private record Rotation(String previousHash, String next, Instant acceptedUntil) {
	}
}
