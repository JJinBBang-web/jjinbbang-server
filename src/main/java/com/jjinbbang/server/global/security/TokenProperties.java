package com.jjinbbang.server.global.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 사용자 토큰 설정.
 *
 * @param secret            액세스 토큰 서명 키. 32바이트 이상
 * @param accessTokenTtl    액세스 토큰 유효 시간
 * @param refreshTokenTtl   리프레시 토큰 유효 시간. 교체할 때마다 다시 시작한다
 * @param refreshTokenGrace 교체 직후 직전 리프레시 토큰을 더 받아주는 시간
 */
@ConfigurationProperties("app.token")
public record TokenProperties(
	String secret,
	Duration accessTokenTtl,
	Duration refreshTokenTtl,
	Duration refreshTokenGrace
) {

	private static final int MIN_SECRET_BYTES = 32;

	public TokenProperties {
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
			throw new IllegalArgumentException("app.token.secret 은 32바이트 이상이어야 합니다.");
		}
	}

	SecretKey secretKey() {
		return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	/** 설정값이 로그에 찍혀도 서명 키는 나오지 않게 한다. */
	@Override
	public String toString() {
		return "TokenProperties[accessTokenTtl=%s, refreshTokenTtl=%s, refreshTokenGrace=%s]"
			.formatted(accessTokenTtl, refreshTokenTtl, refreshTokenGrace);
	}
}
