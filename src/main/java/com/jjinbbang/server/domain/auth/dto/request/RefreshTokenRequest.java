package com.jjinbbang.server.domain.auth.dto.request;

/** 앱이 재발급과 로그아웃에 쓴다. 웹은 쿠키로 보내므로 본문이 없다. */
public record RefreshTokenRequest(String refreshToken) {
}
