package com.jjinbbang.server.domain.auth.type;

public enum LoginStatus {
	LOGGED_IN,
	/** 필수 약관에 동의해야 로그인할 수 있다. */
	TERMS_REQUIRED
}
