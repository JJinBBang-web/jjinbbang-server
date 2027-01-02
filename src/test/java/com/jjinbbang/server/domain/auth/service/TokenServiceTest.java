package com.jjinbbang.server.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import com.jjinbbang.server.domain.auth.dto.TokenPair;
import com.jjinbbang.server.domain.auth.exception.AuthErrorCode;
import com.jjinbbang.server.domain.auth.repository.RefreshTokenRepository;
import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation;
import com.jjinbbang.server.domain.auth.repository.RefreshTokenRotation.Status;
import com.jjinbbang.server.global.error.BusinessException;
import com.jjinbbang.server.global.security.ActiveUserChecker;
import com.jjinbbang.server.global.security.TokenProperties;

@DisplayName("토큰 발급과 재발급")
class TokenServiceTest {

	private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
	private final JwtEncoder jwtEncoder = mock(JwtEncoder.class);
	private final ActiveUserChecker activeUserChecker = mock(ActiveUserChecker.class);
	private final TokenService tokenService = new TokenService(repository, jwtEncoder,
		new TokenProperties("test-only-secret-0123456789-0123456789",
			Duration.ofMinutes(30), Duration.ofDays(30), Duration.ofSeconds(10)),
		activeUserChecker);

	@Test
	@DisplayName("로그인하면 30분짜리 액세스 토큰과 리프레시 토큰을 발급한다")
	void issue() {
		// given
		givenAccessToken("access");
		given(repository.create(7L)).willReturn("refresh");

		// when
		TokenPair tokens = tokenService.issue(7L);

		// then
		assertThat(tokens).isEqualTo(new TokenPair("access", "refresh"));
		ArgumentCaptor<JwtEncoderParameters> captor = ArgumentCaptor.forClass(JwtEncoderParameters.class);
		verify(jwtEncoder).encode(captor.capture());
		var claims = captor.getValue().getClaims();
		assertThat(claims.getSubject()).isEqualTo("7");
		assertThat(Duration.between(claims.getIssuedAt(), claims.getExpiresAt())).isEqualTo(Duration.ofMinutes(30));
	}

	@Test
	@DisplayName("재발급하면 새 액세스 토큰과 교체된 리프레시 토큰을 준다")
	void reissue() {
		// given
		givenAccessToken("new-access");
		given(repository.rotate("refresh")).willReturn(new RefreshTokenRotation(Status.ROTATED, 7L, "new-refresh"));
		given(activeUserChecker.isActive(7L)).willReturn(true);

		// when
		TokenPair tokens = tokenService.reissue("refresh");

		// then
		assertThat(tokens).isEqualTo(new TokenPair("new-access", "new-refresh"));
	}

	@Test
	@DisplayName("탈퇴한 회원은 재발급하지 않고 그 기기의 로그인을 지운다")
	void reissueInactiveUser() {
		// given
		given(repository.rotate("refresh")).willReturn(new RefreshTokenRotation(Status.ROTATED, 7L, "new-refresh"));
		given(activeUserChecker.isActive(7L)).willReturn(false);

		// when & then
		assertThatThrownBy(() -> tokenService.reissue("refresh"))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN));
		verify(repository).delete("new-refresh");
	}

	@ParameterizedTest
	@EnumSource(value = Status.class, names = "ROTATED", mode = EnumSource.Mode.EXCLUDE)
	@DisplayName("교체하지 못한 토큰은 이유와 관계없이 다시 로그인하게 한다")
	void reissueRejected(Status status) {
		// given
		given(repository.rotate("refresh")).willReturn(new RefreshTokenRotation(status, null, null));

		// when & then
		assertThatThrownBy(() -> tokenService.reissue("refresh"))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.INVALID_REFRESH_TOKEN));
	}

	private void givenAccessToken(String value) {
		given(jwtEncoder.encode(any())).willReturn(
			Jwt.withTokenValue(value).header("alg", "HS256").subject("7").build());
	}
}
