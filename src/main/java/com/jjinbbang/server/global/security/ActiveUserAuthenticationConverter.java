package com.jjinbbang.server.global.security;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import lombok.RequiredArgsConstructor;

/** 서명과 만료를 통과한 토큰이라도, 탈퇴했거나 없는 회원이면 인증 실패(401)로 처리한다. */
@RequiredArgsConstructor
class ActiveUserAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final ActiveUserChecker activeUserChecker;

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		if (!activeUserChecker.isActive(Long.valueOf(jwt.getSubject()))) {
			throw new InvalidBearerTokenException("Inactive user");
		}
		return new JwtAuthenticationToken(jwt, List.of());
	}
}
