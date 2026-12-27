package com.jjinbbang.server.domain.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jjinbbang.server.domain.auth.dto.LoginResult;
import com.jjinbbang.server.domain.auth.type.ClientType;
import com.jjinbbang.server.domain.auth.type.LoginStatus;

/**
 * {@code LOGGED_IN} 이면 {@code accessToken}(앱은 {@code refreshToken} 도),
 * {@code TERMS_REQUIRED} 이면 {@code signupToken} 이 있다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LoginResponse(LoginStatus status, String accessToken, String refreshToken, String signupToken) {

	public static LoginResponse of(LoginResult result, ClientType client) {
		if (result.status() == LoginStatus.TERMS_REQUIRED) {
			return new LoginResponse(result.status(), null, null, result.signupToken());
		}
		TokenResponse tokens = TokenResponse.of(result.tokens(), client);
		return new LoginResponse(result.status(), tokens.accessToken(), tokens.refreshToken(), null);
	}
}
