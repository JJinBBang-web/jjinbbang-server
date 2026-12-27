package com.jjinbbang.server.domain.auth.dto.request;

import java.util.Map;

import com.jjinbbang.server.domain.user.type.AgreementType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 약관 동의와 가입. 보내지 않은 약관은 동의하지 않은 것으로 본다. */
public record SignupRequest(
	@NotBlank(message = "가입용 임시 토큰은 필수입니다.") String signupToken,
	@NotNull(message = "약관 동의 여부는 필수입니다.") Map<AgreementType, Boolean> agreements
) {
}
