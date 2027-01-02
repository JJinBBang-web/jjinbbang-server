package com.jjinbbang.server.domain.auth.dto.request;

import jakarta.validation.constraints.NotBlank;

/** 앱 로그인. 카카오 SDK 가 받은 액세스 토큰을 보낸다. */
public record KakaoNativeLoginRequest(
	@NotBlank(message = "카카오 액세스 토큰은 필수입니다.") String accessToken
) {
}
