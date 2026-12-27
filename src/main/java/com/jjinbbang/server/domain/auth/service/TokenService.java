package com.jjinbbang.server.domain.auth.service;

import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.jjinbbang.server.domain.auth.dto.TokenPair;
import com.jjinbbang.server.domain.auth.exception.AuthErrorCode;
import com.jjinbbang.server.domain.auth.repository.RefreshTokenRepository;
import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation;
import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation.Status;
import com.jjinbbang.server.global.security.ActiveUserChecker;
import com.jjinbbang.server.global.security.JwtConfig;
import com.jjinbbang.server.global.security.TokenProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 사용자 토큰의 발급, 재발급, 폐기. */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenService {

	private final RefreshTokenRepository refreshTokenRepository;
	private final JwtEncoder jwtEncoder;
	private final TokenProperties properties;
	private final ActiveUserChecker activeUserChecker;

	/** 새 기기에서 로그인했을 때 쓴다. 다른 기기의 로그인은 그대로 둔다. */
	public TokenPair issue(Long userId) {
		return new TokenPair(accessToken(userId), refreshTokenRepository.create(userId));
	}

	public TokenPair reissue(String refreshToken) {
		RefreshTokenRotation rotation = refreshTokenRepository.rotate(refreshToken);
		if (rotation.status() == Status.REUSED) {
			log.warn("이미 교체된 리프레시 토큰이 다시 쓰여 해당 로그인을 끊었습니다.");
		}
		if (rotation.status() != Status.ROTATED) {
			throw AuthErrorCode.INVALID_REFRESH_TOKEN.exception();
		}
		// 탈퇴한 회원에게 토큰을 주면 화면이 401 과 재발급을 되풀이하게 된다.
		if (!activeUserChecker.isActive(rotation.userId())) {
			refreshTokenRepository.delete(rotation.refreshToken());
			throw AuthErrorCode.INVALID_REFRESH_TOKEN.exception();
		}
		return new TokenPair(accessToken(rotation.userId()), rotation.refreshToken());
	}

	/** 이 기기만 로그아웃한다. 이미 끊긴 로그인이어도 실패하지 않는다. */
	public void revoke(String refreshToken) {
		refreshTokenRepository.delete(refreshToken);
	}

	private String accessToken(Long userId) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(JwtConfig.ISSUER)
			.subject(userId.toString())
			.issuedAt(now)
			.expiresAt(now.plus(properties.accessTokenTtl()))
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}
}
