package com.jjinbbang.server.domain.auth.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 리프레시 토큰의 형식. {@code {로그인 ID}.{난수}} 이며, 보관할 때는 {@link #hash()} 만 남긴다. */
record RefreshToken(String sessionId, String value) {

	private static final Pattern FORMAT = Pattern.compile("([\\w-]{22})\\.[\\w-]{43}");
	private static final int SESSION_ID_BYTES = 16;
	private static final int SECRET_BYTES = 32;
	private static final SecureRandom RANDOM = new SecureRandom();

	static RefreshToken create() {
		return createFor(randomText(SESSION_ID_BYTES));
	}

	static Optional<RefreshToken> parse(String value) {
		return Optional.ofNullable(value)
			.map(FORMAT::matcher)
			.filter(Matcher::matches)
			.map(matcher -> new RefreshToken(matcher.group(1), value));
	}

	/** 같은 로그인에서 쓸 다음 토큰을 만든다. */
	RefreshToken next() {
		return createFor(sessionId);
	}

	String hash() {
		try {
			return HexFormat.of().formatHex(
				MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static RefreshToken createFor(String sessionId) {
		return new RefreshToken(sessionId, sessionId + "." + randomText(SECRET_BYTES));
	}

	private static String randomText(int bytes) {
		byte[] value = new byte[bytes];
		RANDOM.nextBytes(value);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
	}
}
