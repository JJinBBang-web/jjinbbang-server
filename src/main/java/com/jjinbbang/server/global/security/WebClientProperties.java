package com.jjinbbang.server.global.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 브라우저에서 접속하는 프론트 설정.
 *
 * @param allowedOrigins API 를 부를 수 있는 프론트 주소
 * @param secureCookie   쿠키를 HTTPS 에서만 보낼지. 로컬에서만 끈다
 */
@ConfigurationProperties("app.web")
public record WebClientProperties(
	@DefaultValue List<String> allowedOrigins,
	@DefaultValue("true") boolean secureCookie
) {
}
