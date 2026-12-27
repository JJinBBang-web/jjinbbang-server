package com.jjinbbang.server.domain.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jjinbbang.server.domain.auth.dto.TokenPair;
import com.jjinbbang.server.domain.auth.type.ClientType;

/** 웹은 리프레시 토큰을 쿠키로 받으므로 본문에는 넣지 않는다. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TokenResponse(String accessToken, String refreshToken) {

	public static TokenResponse of(TokenPair tokens, ClientType client) {
		return new TokenResponse(tokens.accessToken(), client == ClientType.APP ? tokens.refreshToken() : null);
	}
}
