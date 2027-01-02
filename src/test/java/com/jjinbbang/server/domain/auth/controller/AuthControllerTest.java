package com.jjinbbang.server.domain.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.jjinbbang.server.domain.auth.dto.TokenPair;
import com.jjinbbang.server.domain.auth.service.AuthService;
import com.jjinbbang.server.domain.auth.service.TokenService;
import com.jjinbbang.server.global.error.GlobalExceptionHandler;

import jakarta.servlet.http.Cookie;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthController 리프레시 토큰 전달 방식")
class AuthControllerTest {

	@Mock
	private AuthService authService;

	@Mock
	private TokenService tokenService;

	@Mock
	private RefreshTokenCookie refreshTokenCookie;

	@InjectMocks
	private AuthController authController;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(authController)
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/auth/refresh", "/api/auth/logout"})
	@DisplayName("쿠키와 본문에 토큰이 모두 있으면 400이고, 토큰과 쿠키를 건드리지 않는다")
	void rejectsCookieAndBodyTogether(String path) throws Exception {
		// when
		ResultActions result = send(path, "web-token", "{\"refreshToken\":\"app-token\"}");

		// then
		result.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("MULTIPLE_REFRESH_TOKENS"));
		then(tokenService).shouldHaveNoInteractions();
		then(refreshTokenCookie).shouldHaveNoInteractions();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{}", "{\"refreshToken\":null}", "{\"refreshToken\":\"\"}"})
	@DisplayName("쿠키가 있고 본문의 토큰이 비어 있으면 웹 요청으로 처리한다")
	void emptyBodyTokenIsWebRequest(String body) throws Exception {
		// given
		given(tokenService.reissue("web-token")).willReturn(new TokenPair("access", "next"));

		// when & then
		send("/api/auth/refresh", "web-token", body)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.refreshToken").doesNotExist());
		send("/api/auth/logout", "web-token", body).andExpect(status().isOk());

		then(refreshTokenCookie).should().add(any(), eq("next"));
		then(tokenService).should().revoke("web-token");
		then(refreshTokenCookie).should().clear(any());
	}

	@Test
	@DisplayName("본문에만 토큰이 있으면 앱 요청으로 처리하고 쿠키를 쓰지 않는다")
	void bodyTokenIsAppRequest() throws Exception {
		// given
		String body = "{\"refreshToken\":\"app-token\"}";
		given(tokenService.reissue("app-token")).willReturn(new TokenPair("access", "next"));

		// when & then
		send("/api/auth/refresh", null, body)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.refreshToken").value("next"));
		send("/api/auth/logout", null, body).andExpect(status().isOk());

		then(tokenService).should().revoke("app-token");
		then(refreshTokenCookie).shouldHaveNoInteractions();
	}

	private ResultActions send(String path, String cookie, String body) throws Exception {
		var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
		if (cookie != null) {
			request.cookie(new Cookie(RefreshTokenCookie.NAME, cookie));
		}
		return mockMvc.perform(request);
	}
}
