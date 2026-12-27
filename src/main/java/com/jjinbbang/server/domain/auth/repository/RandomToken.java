package com.jjinbbang.server.domain.auth.repository;

import java.security.SecureRandom;
import java.util.Base64;

/** 추측할 수 없는 토큰 문자열. URL 과 쿠키에 그대로 쓸 수 있다. */
final class RandomToken {

	private static final SecureRandom RANDOM = new SecureRandom();

	private RandomToken() {
	}

	static String ofBytes(int length) {
		byte[] value = new byte[length];
		RANDOM.nextBytes(value);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
	}
}
