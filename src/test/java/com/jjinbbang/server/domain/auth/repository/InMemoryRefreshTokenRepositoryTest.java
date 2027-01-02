package com.jjinbbang.server.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation.Status;
import com.jjinbbang.server.global.security.TokenProperties;

@DisplayName("리프레시 토큰 메모리 보관소")
class InMemoryRefreshTokenRepositoryTest extends RefreshTokenRepositoryContract {

	private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

	@Override
	RefreshTokenRepository repository(TokenProperties properties) {
		return new InMemoryRefreshTokenRepository(properties);
	}

	@Test
	@DisplayName("마지막 교체 후 30일이 지나면 만료된다")
	void expiresAfterLastRotation() {
		// given
		Clock clock = mock(Clock.class);
		given(clock.instant()).willReturn(START);
		repository = new InMemoryRefreshTokenRepository(properties(Duration.ofSeconds(10)), clock);
		String token = repository.create(7L);

		// when: 29일째에 교체하면 그때부터 다시 30일이다
		given(clock.instant()).willReturn(START.plus(Duration.ofDays(29)));
		String rotated = repository.rotate(token).refreshToken();
		given(clock.instant()).willReturn(START.plus(Duration.ofDays(58)));
		String last = repository.rotate(rotated).refreshToken();
		given(clock.instant()).willReturn(START.plus(Duration.ofDays(88)));

		// then
		assertThat(last).isNotNull();
		assertThat(repository.rotate(last).status()).isEqualTo(Status.NOT_FOUND);
	}
}
