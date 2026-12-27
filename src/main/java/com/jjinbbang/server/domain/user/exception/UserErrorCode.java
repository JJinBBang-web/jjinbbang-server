package com.jjinbbang.server.domain.user.exception;

import org.springframework.http.HttpStatus;

import com.jjinbbang.server.global.error.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

	REQUIRED_AGREEMENT_MISSING(HttpStatus.BAD_REQUEST, "필수 약관에 모두 동의해야 합니다."),
	WITHDRAWN_USER(HttpStatus.FORBIDDEN, "탈퇴한 계정입니다. 탈퇴 후 30일이 지나야 다시 가입할 수 있습니다."),
	;

	private final HttpStatus status;
	private final String message;
}
