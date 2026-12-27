package com.jjinbbang.server.domain.auth.repository;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

@Repository
@ConditionalOnProperty(prefix = "app.token", name = "store", havingValue = "memory", matchIfMissing = true)
public class InMemorySignupTokenRepository implements SignupTokenRepository {

	private final Map<String, Entry> entries = new ConcurrentHashMap<>();
	private final Clock clock;

	@Autowired
	public InMemorySignupTokenRepository() {
		this(Clock.systemUTC());
	}

	InMemorySignupTokenRepository(Clock clock) {
		this.clock = clock;
	}

	@Override
	public String create(PendingSignup signup) {
		Instant now = clock.instant();
		entries.values().removeIf(entry -> entry.isExpired(now));

		String token = RandomToken.ofBytes(TOKEN_BYTES);
		entries.put(token, new Entry(signup, now.plus(TTL)));
		return token;
	}

	@Override
	public Optional<PendingSignup> consume(String token) {
		return Optional.ofNullable(entries.remove(token))
			.filter(entry -> !entry.isExpired(clock.instant()))
			.map(Entry::signup);
	}

	private record Entry(PendingSignup signup, Instant expiresAt) {

		boolean isExpired(Instant now) {
			return !now.isBefore(expiresAt);
		}
	}
}
