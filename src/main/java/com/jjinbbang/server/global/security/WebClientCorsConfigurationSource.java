package com.jjinbbang.server.global.security;

import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import jakarta.servlet.http.HttpServletRequest;

/** 등록한 프론트 주소에서만 브라우저가 사용자 API 를 부를 수 있게 한다. */
class WebClientCorsConfigurationSource implements CorsConfigurationSource {

	private final CorsConfiguration configuration = new CorsConfiguration();

	WebClientCorsConfigurationSource(WebClientProperties properties) {
		configuration.setAllowedOrigins(properties.allowedOrigins());
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
		configuration.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
		// 리프레시 토큰 쿠키를 주고받으려면 필요하다.
		configuration.setAllowCredentials(true);
		configuration.setMaxAge(Duration.ofHours(1));
	}

	@Override
	public CorsConfiguration getCorsConfiguration(HttpServletRequest request) {
		return configuration;
	}
}
