package com.jjinbbang.server.domain.auth.dto;

import com.jjinbbang.server.domain.auth.type.LoginStatus;

/** 로그인 결과. {@code LOGGED_IN} 이면 {@code tokens}, {@code TERMS_REQUIRED} 이면 {@code signupToken} 만 있다. */
public record LoginResult(LoginStatus status, TokenPair tokens, String signupToken) {

	public static LoginResult loggedIn(TokenPair tokens) {
		return new LoginResult(LoginStatus.LOGGED_IN, tokens, null);
	}

	public static LoginResult termsRequired(String signupToken) {
		return new LoginResult(LoginStatus.TERMS_REQUIRED, null, signupToken);
	}
}
