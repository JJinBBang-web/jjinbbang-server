package com.jjinbbang.server.domain.auth.repository;

/** 리프레시 토큰 교체 결과. {@code ROTATED} 가 아니면 {@code userId} 와 {@code refreshToken} 은 {@code null} 이다. */
public record RefreshTokenRotation(Status status, Long userId, String refreshToken) {

	public enum Status {
		/** 교체했거나, 방금 교체된 토큰을 그대로 돌려줬다. */
		ROTATED,
		/** 없는 로그인이다. 만료됐거나 로그아웃했다. */
		NOT_FOUND,
		/** 이미 교체된 토큰이 다시 쓰였다. 도난으로 보고 해당 기기의 로그인을 끊었다. */
		REUSED
	}

	static RefreshTokenRotation failed(Status status) {
		return new RefreshTokenRotation(status, null, null);
	}
}
