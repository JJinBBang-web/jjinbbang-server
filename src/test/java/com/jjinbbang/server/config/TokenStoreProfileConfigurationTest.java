package com.jjinbbang.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.AbstractEnvironment;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.ClassPathResource;

@DisplayName("프로파일별 토큰 보관소 설정")
class TokenStoreProfileConfigurationTest {

	private static final String TOKEN_STORE = "app.token.store";
	private static final String REDIS_HOST = "spring.data.redis.host";

	@Test
	@DisplayName("프로파일을 덮어쓰지 않으면 메모리를 쓴다")
	void baseDefaultsToMemory() throws IOException {
		// given
		ConfigurableEnvironment environment = environment(null, Map.of());

		// when
		String store = environment.getProperty(TOKEN_STORE);

		// then
		assertThat(store).isEqualTo("memory");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"dev", "prod"})
	@DisplayName("배포 프로파일은 TOKEN_STORE 가 빠져도 Redis 를 쓴다")
	void deployedProfilesDefaultToRedis(String profile) throws IOException {
		// given
		ConfigurableEnvironment environment = environment(profile, Map.of());

		// when
		String store = environment.getProperty(TOKEN_STORE);

		// then
		assertThat(store).isEqualTo("redis");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"dev", "prod"})
	@DisplayName("배포 프로파일은 REDIS_HOST 가 빠지면 localhost 로 대신하지 않고 실패한다")
	void deployedProfilesRequireRedisHost(String profile) throws IOException {
		// given
		ConfigurableEnvironment environment = environment(profile, Map.of());

		// when & then
		assertThatThrownBy(() -> environment.getProperty(REDIS_HOST))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("REDIS_HOST");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"dev", "prod"})
	@DisplayName("배포 프로파일은 주입된 REDIS_HOST 를 그대로 쓴다")
	void deployedProfilesUseInjectedRedisHost(String profile) throws IOException {
		// given
		ConfigurableEnvironment environment = environment(profile, Map.of("REDIS_HOST", "redis.internal"));

		// when
		String host = environment.getProperty(REDIS_HOST);

		// then
		assertThat(host).isEqualTo("redis.internal");
	}

	/** 실제 OS 환경변수가 섞이지 않도록 빈 Environment 에 yml 과 주어진 값만 올린다. */
	private ConfigurableEnvironment environment(String profile, Map<String, Object> variables) throws IOException {
		ConfigurableEnvironment environment = new AbstractEnvironment() {
		};
		MutablePropertySources sources = environment.getPropertySources();
		sources.addFirst(new MapPropertySource("variables", variables));
		if (profile != null) {
			String fileName = "application-" + profile + ".yml";
			new YamlPropertySourceLoader().load(fileName, new ClassPathResource(fileName)).forEach(sources::addLast);
		}
		new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"))
			.forEach(sources::addLast);
		return environment;
	}
}
