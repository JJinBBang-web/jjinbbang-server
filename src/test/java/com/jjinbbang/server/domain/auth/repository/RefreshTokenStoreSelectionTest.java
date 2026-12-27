package com.jjinbbang.server.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.jjinbbang.server.global.security.TokenProperties;

@DisplayName("리프레시 토큰 보관소 선택")
class RefreshTokenStoreSelectionTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withBean(TokenProperties.class, () -> RefreshTokenRepositoryContract.properties(Duration.ofSeconds(10)))
		.withBean(StringRedisTemplate.class, () -> mock(StringRedisTemplate.class))
		.withUserConfiguration(Repositories.class);

	@Test
	@DisplayName("설정이 없으면 메모리를 쓴다")
	void defaultsToMemory() {
		runner.run(context -> assertThat(context).getBean(RefreshTokenRepository.class)
			.isInstanceOf(InMemoryRefreshTokenRepository.class));
	}

	@Test
	@DisplayName("redis 로 설정하면 Redis 를 쓴다")
	void usesRedis() {
		runner.withPropertyValues("app.token.store=redis")
			.run(context -> assertThat(context).getBean(RefreshTokenRepository.class)
				.isInstanceOf(RedisRefreshTokenRepository.class));
	}

	@Import({InMemoryRefreshTokenRepository.class, RedisRefreshTokenRepository.class})
	static class Repositories {
	}
}
