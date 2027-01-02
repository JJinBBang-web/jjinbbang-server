package com.jjinbbang.server.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("사용자 토큰 설정")
class TokenPropertiesTest {

	@Test
	@DisplayName("서명 키가 32바이트보다 짧으면 만들 수 없다")
	void rejectsShortSecret() {
		assertThatThrownBy(() -> properties("a".repeat(31))).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> properties(null)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("문자열로 바꿔도 서명 키가 나오지 않는다")
	void hidesSecret() {
		String secret = "s".repeat(32);

		assertThat(properties(secret).toString()).doesNotContain(secret);
	}

	private static TokenProperties properties(String secret) {
		return new TokenProperties(secret, Duration.ofMinutes(30), Duration.ofDays(30), Duration.ofSeconds(10));
	}
}
