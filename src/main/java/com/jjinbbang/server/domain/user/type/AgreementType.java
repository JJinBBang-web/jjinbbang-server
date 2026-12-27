package com.jjinbbang.server.domain.user.type;

import java.util.Map;
import java.util.Set;

public enum AgreementType {
	AGE_14,
	TERMS_OF_SERVICE,
	PRIVACY_POLICY,
	MARKETING;

	/** 동의해야 가입할 수 있는 약관. */
	public static final Set<AgreementType> REQUIRED = Set.of(AGE_14, TERMS_OF_SERVICE, PRIVACY_POLICY);

	public static boolean hasAllRequired(Map<AgreementType, Boolean> agreements) {
		return REQUIRED.stream().allMatch(type -> Boolean.TRUE.equals(agreements.get(type)));
	}
}
