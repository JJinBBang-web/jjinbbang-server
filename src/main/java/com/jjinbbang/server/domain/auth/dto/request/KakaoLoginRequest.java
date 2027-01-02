package com.jjinbbang.server.domain.auth.dto.request;

import jakarta.validation.constraints.NotBlank;

/** 웹 로그인. {@code redirectUri} 는 카카오에서 코드를 받을 때 쓴 주소와 같아야 한다. */
public record KakaoLoginRequest(
	@NotBlank(message = "카카오 인가 코드는 필수입니다.") String code,
	@NotBlank(message = "리다이렉트 주소는 필수입니다.") String redirectUri
) {
}
