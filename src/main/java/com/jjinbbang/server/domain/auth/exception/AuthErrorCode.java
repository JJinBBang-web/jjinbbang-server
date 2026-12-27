package com.jjinbbang.server.domain.auth.exception;

import org.springframework.http.HttpStatus;

import com.jjinbbang.server.global.error.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AuthErrorCode implements ErrorCode {

	INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
	INVALID_SIGNUP_TOKEN(HttpStatus.UNAUTHORIZED, "가입 시간이 지났습니다. 처음부터 다시 로그인해 주세요."),
	KAKAO_LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "카카오 로그인에 실패했습니다. 다시 시도해 주세요."),
	KAKAO_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "지금은 카카오 로그인을 사용할 수 없습니다. 잠시 후 다시 시도해 주세요."),
	;

	private final HttpStatus status;
	private final String message;
}
