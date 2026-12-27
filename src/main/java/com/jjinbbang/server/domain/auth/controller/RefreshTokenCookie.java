package com.jjinbbang.server.domain.auth.controller;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.jjinbbang.server.global.security.TokenProperties;
import com.jjinbbang.server.global.security.WebClientProperties;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 웹의 리프레시 토큰 쿠키.
 *
 * <p>자바스크립트가 읽을 수 없고(HttpOnly), 인증 API 에만 붙으며, 다른 사이트가 보낸 요청에는
 * 붙지 않는다(SameSite=Lax). 그래서 프론트와 API 는 같은 상위 도메인을 써야 한다.
 */
@Component
@RequiredArgsConstructor
class RefreshTokenCookie {

	static final String NAME = "JJINBBANG_REFRESH_TOKEN";

	private final TokenProperties tokenProperties;
	private final WebClientProperties webClientProperties;

	void add(HttpServletResponse response, String refreshToken) {
		write(response, refreshToken, tokenProperties.refreshTokenTtl());
	}

	void clear(HttpServletResponse response) {
		write(response, "", Duration.ZERO);
	}

	private void write(HttpServletResponse response, String value, Duration maxAge) {
		response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(NAME, value)
			.httpOnly(true)
			.secure(webClientProperties.secureCookie())
			.sameSite("Lax")
			.path(AuthController.PATH)
			.maxAge(maxAge)
			.build()
			.toString());
	}
}
