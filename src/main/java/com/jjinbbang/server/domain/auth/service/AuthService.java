package com.jjinbbang.server.domain.auth.service;

import java.util.Map;

import org.springframework.stereotype.Service;

import com.jjinbbang.server.domain.auth.client.KakaoClient;
import com.jjinbbang.server.domain.auth.client.KakaoUser;
import com.jjinbbang.server.domain.auth.dto.LoginResult;
import com.jjinbbang.server.domain.auth.dto.SignupResult;
import com.jjinbbang.server.domain.auth.exception.AuthErrorCode;
import com.jjinbbang.server.domain.auth.repository.PendingSignup;
import com.jjinbbang.server.domain.auth.repository.SignupTokenRepository;
import com.jjinbbang.server.domain.auth.type.ClientType;
import com.jjinbbang.server.domain.user.exception.UserErrorCode;
import com.jjinbbang.server.domain.user.service.UserAccountService;
import com.jjinbbang.server.domain.user.type.AgreementType;
import com.jjinbbang.server.domain.user.type.Provider;

import lombok.RequiredArgsConstructor;

/**
 * 소셜 로그인과 가입의 순서를 정한다.
 *
 * <p>카카오와 Redis 호출이 섞여 있어 여기에는 트랜잭션을 걸지 않는다. DB 작업은
 * {@link UserAccountService} 가 자기 트랜잭션에서 한다.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

	private final KakaoClient kakaoClient;
	private final UserAccountService userAccountService;
	private final SignupTokenRepository signupTokenRepository;
	private final TokenService tokenService;

	public LoginResult loginWithKakaoCode(String code, String redirectUri) {
		return login(kakaoClient.getUserByCode(code, redirectUri), ClientType.WEB);
	}

	public LoginResult loginWithKakaoAccessToken(String accessToken) {
		return login(kakaoClient.getUserByAccessToken(accessToken), ClientType.APP);
	}

	public SignupResult signUp(String signupToken, Map<AgreementType, Boolean> agreements) {
		// 임시 토큰은 한 번만 쓸 수 있으므로, 약관이 빠진 요청은 토큰을 쓰기 전에 돌려보낸다.
		if (!AgreementType.hasAllRequired(agreements)) {
			throw UserErrorCode.REQUIRED_AGREEMENT_MISSING.exception();
		}
		PendingSignup signup = signupTokenRepository.consume(signupToken)
			.orElseThrow(AuthErrorCode.INVALID_SIGNUP_TOKEN::exception);

		Long userId = userAccountService.signUp(
			signup.provider(), signup.providerId(), signup.email(), agreements);
		return new SignupResult(signup.client(), tokenService.issue(userId));
	}

	private LoginResult login(KakaoUser kakaoUser, ClientType client) {
		return userAccountService.findLoginableUserId(Provider.KAKAO, kakaoUser.id())
			.map(userId -> LoginResult.loggedIn(tokenService.issue(userId)))
			.orElseGet(() -> LoginResult.termsRequired(signupTokenRepository.create(
				new PendingSignup(Provider.KAKAO, kakaoUser.id(), kakaoUser.email(), client))));
	}
}
