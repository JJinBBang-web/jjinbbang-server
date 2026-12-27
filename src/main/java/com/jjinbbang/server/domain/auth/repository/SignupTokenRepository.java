package com.jjinbbang.server.domain.auth.repository;

import java.time.Duration;
import java.util.Optional;

/** 가입용 임시 토큰 보관소. {@code app.token.store} 에 따라 메모리나 Redis 를 쓴다. */
public interface SignupTokenRepository {

	Duration TTL = Duration.ofMinutes(10);
	int TOKEN_BYTES = 32;

	/** 가입 정보를 보관하고 임시 토큰을 돌려준다. */
	String create(PendingSignup signup);

	/** 가입 정보를 꺼내고 토큰을 지운다. 토큰은 한 번만 쓸 수 있다. */
	Optional<PendingSignup> consume(String token);
}
