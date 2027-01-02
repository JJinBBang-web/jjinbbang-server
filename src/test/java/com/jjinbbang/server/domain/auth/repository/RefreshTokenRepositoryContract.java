package com.jjinbbang.server.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation.Status;
import com.jjinbbang.server.global.security.TokenProperties;

/** 어떤 보관소를 쓰든 똑같이 지켜야 하는 규칙. 구현별 테스트가 이 클래스를 상속한다. */
abstract class RefreshTokenRepositoryContract {

	static final Duration TTL = Duration.ofDays(30);

	RefreshTokenRepository repository;

	abstract RefreshTokenRepository repository(TokenProperties properties);

	@BeforeEach
	void createRepository() {
		repository = repository(properties(Duration.ofSeconds(10)));
	}

	@Test
	@DisplayName("토큰을 교체하면 회원 ID와 새 토큰을 주고, 새 토큰을 다시 쓸 수 있다")
	void rotate() {
		// given
		String token = repository.create(7L);

		// when
		RefreshTokenRotation rotation = repository.rotate(token);

		// then
		assertThat(rotation.status()).isEqualTo(Status.ROTATED);
		assertThat(rotation.userId()).isEqualTo(7L);
		assertThat(rotation.refreshToken()).isNotEqualTo(token);
		assertThat(repository.rotate(rotation.refreshToken()).status()).isEqualTo(Status.ROTATED);
	}

	@Test
	@DisplayName("같은 토큰으로 동시에 요청하면 모두 같은 새 토큰을 받는다")
	void concurrentRotationReturnsSameToken() throws Exception {
		// given
		String token = repository.create(7L);
		Callable<RefreshTokenRotation> rotate = () -> repository.rotate(token);

		// when
		Set<RefreshTokenRotation> results;
		try (ExecutorService executor = Executors.newFixedThreadPool(16)) {
			results = executor.invokeAll(IntStream.range(0, 32).mapToObj(i -> rotate).toList()).stream()
				.map(RefreshTokenRepositoryContract::get)
				.collect(Collectors.toSet());
		}

		// then
		assertThat(results).hasSize(1);
		RefreshTokenRotation result = results.iterator().next();
		assertThat(result.status()).isEqualTo(Status.ROTATED);
		assertThat(repository.rotate(result.refreshToken()).status()).isEqualTo(Status.ROTATED);
	}

	@Test
	@DisplayName("허용 시간이 지난 옛 토큰을 쓰면 그 기기의 로그인만 끊는다")
	void reuseAfterGraceRevokesOnlyThatSession() throws Exception {
		// given
		repository = repository(properties(Duration.ofMillis(50)));
		String stolen = repository.create(7L);
		String otherDevice = repository.create(7L);
		String current = repository.rotate(stolen).refreshToken();
		Thread.sleep(200);

		// when
		RefreshTokenRotation reused = repository.rotate(stolen);

		// then
		assertThat(reused).isEqualTo(new RefreshTokenRotation(Status.REUSED, null, null));
		assertThat(repository.rotate(current).status()).isEqualTo(Status.NOT_FOUND);
		assertThat(repository.rotate(otherDevice).status()).isEqualTo(Status.ROTATED);
	}

	@Test
	@DisplayName("로그아웃하면 그 기기의 로그인만 끊는다")
	void deleteRevokesOnlyThatSession() {
		// given
		String token = repository.create(7L);
		String otherDevice = repository.create(7L);

		// when
		repository.delete(token);

		// then
		assertThat(repository.rotate(token).status()).isEqualTo(Status.NOT_FOUND);
		assertThat(repository.rotate(otherDevice).status()).isEqualTo(Status.ROTATED);
	}

	@Test
	@DisplayName("교체 직후에는 직전 토큰으로도 로그아웃할 수 있다")
	void deleteWithPreviousToken() {
		// given
		String previous = repository.create(7L);
		String current = repository.rotate(previous).refreshToken();

		// when
		repository.delete(previous);

		// then
		assertThat(repository.rotate(current).status()).isEqualTo(Status.NOT_FOUND);
	}

	@Test
	@DisplayName("난수가 틀린 토큰으로는 로그아웃시킬 수 없다")
	void deleteIgnoresForgedToken() {
		// given
		String token = repository.create(7L);
		String forged = token.substring(0, token.indexOf('.') + 1) + "A".repeat(43);

		// when
		repository.delete(forged);

		// then
		assertThat(repository.rotate(token).status()).isEqualTo(Status.ROTATED);
	}

	@Test
	@DisplayName("형식이 틀린 토큰은 없는 로그인으로 처리한다")
	void malformedToken() {
		for (String token : new String[] {null, "", "abc", "a.b", "*.*"}) {
			assertThat(repository.rotate(token).status()).isEqualTo(Status.NOT_FOUND);
			repository.delete(token);
		}
	}

	static TokenProperties properties(Duration grace) {
		return new TokenProperties("test-only-secret-0123456789-0123456789", Duration.ofMinutes(30), TTL, grace);
	}

	private static RefreshTokenRotation get(Future<RefreshTokenRotation> future) {
		try {
			return future.get();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
