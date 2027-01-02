package com.jjinbbang.server.domain.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jjinbbang.server.domain.auth.dto.LoginResult;
import com.jjinbbang.server.domain.auth.dto.SignupResult;
import com.jjinbbang.server.domain.auth.dto.TokenPair;
import com.jjinbbang.server.domain.auth.dto.request.KakaoLoginRequest;
import com.jjinbbang.server.domain.auth.dto.request.KakaoNativeLoginRequest;
import com.jjinbbang.server.domain.auth.dto.request.RefreshTokenRequest;
import com.jjinbbang.server.domain.auth.dto.request.SignupRequest;
import com.jjinbbang.server.domain.auth.dto.response.LoginResponse;
import com.jjinbbang.server.domain.auth.dto.response.TokenResponse;
import com.jjinbbang.server.domain.auth.exception.AuthErrorCode;
import com.jjinbbang.server.domain.auth.service.AuthService;
import com.jjinbbang.server.domain.auth.service.TokenService;
import com.jjinbbang.server.domain.auth.type.ClientType;
import com.jjinbbang.server.domain.auth.type.LoginStatus;
import com.jjinbbang.server.global.template.ResTemplate;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(AuthController.PATH)
@RequiredArgsConstructor
public class AuthController {

	/** 리프레시 토큰 쿠키도 이 경로에만 붙는다. */
	static final String PATH = "/api/auth";

	private final AuthService authService;
	private final TokenService tokenService;
	private final RefreshTokenCookie refreshTokenCookie;

	@PostMapping("/kakao")
	public ResTemplate<LoginResponse> loginWithKakao(
		@Valid @RequestBody KakaoLoginRequest request,
		HttpServletResponse response
	) {
		return login(authService.loginWithKakaoCode(request.code(), request.redirectUri()), ClientType.WEB, response);
	}

	@PostMapping("/kakao/native")
	public ResTemplate<LoginResponse> loginWithKakaoNative(
		@Valid @RequestBody KakaoNativeLoginRequest request,
		HttpServletResponse response
	) {
		return login(authService.loginWithKakaoAccessToken(request.accessToken()), ClientType.APP, response);
	}

	@PostMapping("/signup")
	public ResTemplate<TokenResponse> signUp(
		@Valid @RequestBody SignupRequest request,
		HttpServletResponse response
	) {
		SignupResult result = authService.signUp(request.signupToken(), request.agreements());
		return new ResTemplate<>(HttpStatus.OK, "회원 가입 성공", deliverTokens(result.tokens(), result.client(), response));
	}

	/** 웹은 쿠키로, 앱은 본문으로 리프레시 토큰을 보낸다. 새 토큰도 같은 방법으로 돌려준다. */
	@PostMapping("/refresh")
	public ResTemplate<TokenResponse> refresh(
		@CookieValue(name = RefreshTokenCookie.NAME, required = false) String cookie,
		@RequestBody(required = false) RefreshTokenRequest request,
		HttpServletResponse response
	) {
		ClientType client = cookie != null ? ClientType.WEB : ClientType.APP;
		TokenPair tokens = tokenService.reissue(refreshToken(cookie, request));
		return new ResTemplate<>(HttpStatus.OK, "토큰 재발급 성공", deliverTokens(tokens, client, response));
	}

	@PostMapping("/logout")
	public ResTemplate<Void> logout(
		@CookieValue(name = RefreshTokenCookie.NAME, required = false) String cookie,
		@RequestBody(required = false) RefreshTokenRequest request,
		HttpServletResponse response
	) {
		tokenService.revoke(refreshToken(cookie, request));
		if (cookie != null) {
			refreshTokenCookie.clear(response);
		}
		return new ResTemplate<>(HttpStatus.OK, "로그아웃 성공");
	}

	private ResTemplate<LoginResponse> login(LoginResult result, ClientType client, HttpServletResponse response) {
		if (result.status() == LoginStatus.TERMS_REQUIRED) {
			return new ResTemplate<>(HttpStatus.OK, "약관 동의가 필요합니다.", LoginResponse.of(result, client));
		}
		addCookieForWeb(result.tokens(), client, response);
		return new ResTemplate<>(HttpStatus.OK, "로그인 성공", LoginResponse.of(result, client));
	}

	/** 웹이면 리프레시 토큰을 쿠키에 담고, 앱이면 본문에 담는다. */
	private TokenResponse deliverTokens(TokenPair tokens, ClientType client, HttpServletResponse response) {
		addCookieForWeb(tokens, client, response);
		return TokenResponse.of(tokens, client);
	}

	private void addCookieForWeb(TokenPair tokens, ClientType client, HttpServletResponse response) {
		if (client == ClientType.WEB) {
			refreshTokenCookie.add(response, tokens.refreshToken());
		}
	}

	/** 쿠키와 본문에 모두 있으면 어느 로그인을 가리키는지 알 수 없으므로, 둘 다 그대로 두고 거절한다. */
	private static String refreshToken(String cookie, RefreshTokenRequest request) {
		String bodyToken = request == null ? null : request.refreshToken();
		if (cookie == null) {
			return bodyToken;
		}
		if (StringUtils.hasText(bodyToken)) {
			throw AuthErrorCode.MULTIPLE_REFRESH_TOKENS.exception();
		}
		return cookie;
	}
}
