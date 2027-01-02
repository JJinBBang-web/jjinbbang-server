package com.jjinbbang.server.domain.auth.type;

/** 로그인한 클라이언트. 리프레시 토큰을 웹은 쿠키로, 앱은 응답 본문으로 준다. */
public enum ClientType {
	WEB,
	APP
}
