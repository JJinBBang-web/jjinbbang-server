package com.jjinbbang.server.domain.auth.repository;

/**
 * 리프레시 토큰 보관소. 로그인한 기기마다 한 건이다.
 *
 * <p>{@code app.token.store} 로 구현을 고른다. {@code memory}(기본값) 또는 {@code redis}.
 */
public interface RefreshTokenRepository {

	/** 새 로그인을 만들고 리프레시 토큰을 돌려준다. */
	String create(Long userId);

	/** 토큰을 확인하고 새 토큰으로 교체한다. 동시에 온 같은 요청에는 같은 새 토큰을 준다. */
	RefreshTokenRotation rotate(String token);

	/** 이 토큰의 로그인만 끊는다. 이미 끊겼거나 맞지 않는 토큰이면 아무 일도 하지 않는다. */
	void delete(String token);
}
