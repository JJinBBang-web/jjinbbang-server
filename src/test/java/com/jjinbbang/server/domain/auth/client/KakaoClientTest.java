package com.jjinbbang.server.domain.auth.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.jjinbbang.server.domain.auth.exception.AuthErrorCode;
import com.jjinbbang.server.global.error.BusinessException;

@DisplayName("카카오 사용자 확인")
class KakaoClientTest {

	private static final String TOKEN_URL = "https://kauth.kakao.com/oauth/token";
	private static final String TOKEN_INFO_URL = "https://kapi.kakao.com/v1/user/access_token_info";
	private static final String USER_URL = "https://kapi.kakao.com/v2/user/me";
	private static final String REDIRECT_URI = "https://www.example.com/callback";

	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer kakao = MockRestServiceServer.bindTo(builder).build();
	private final KakaoClient client = new KakaoClient(properties("key", "secret", 1L), builder);

	@Test
	@DisplayName("웹은 인가 코드를 토큰으로 바꿔 사용자 ID와 이메일을 가져온다")
	void getUserByCode() {
		// given
		kakao.expect(requestTo(TOKEN_URL)).andExpect(method(HttpMethod.POST))
			.andExpect(content().formDataContains(Map.of("grant_type", "authorization_code", "client_id", "key",
				"client_secret", "secret", "redirect_uri", REDIRECT_URI, "code", "code")))
			.andRespond(withSuccess("{\"access_token\":\"kakao-token\",\"expires_in\":100}", MediaType.APPLICATION_JSON));
		expectUser("""
			{"id":123,"kakao_account":{"email":"a@example.com","is_email_valid":true,"is_email_verified":true}}""");

		// when
		KakaoUser user = client.getUserByCode("code", REDIRECT_URI);

		// then
		assertThat(user).isEqualTo(new KakaoUser("123", "a@example.com"));
		kakao.verify();
	}

	@Test
	@DisplayName("앱은 우리 앱에서 발급된 토큰인지 확인하고, 이메일이 없으면 비워 둔다")
	void getUserByAccessToken() {
		// given
		expectTokenInfo(1);
		expectUser("{\"id\":123}");

		// when & then
		assertThat(client.getUserByAccessToken("kakao-token")).isEqualTo(new KakaoUser("123", null));
		kakao.verify();
	}

	@Test
	@DisplayName("다른 앱에서 발급된 토큰은 사용자 정보를 묻지 않고 거부한다")
	void rejectsTokenOfOtherApp() {
		expectTokenInfo(2);

		assertError(() -> client.getUserByAccessToken("kakao-token"), AuthErrorCode.KAKAO_LOGIN_FAILED);
		kakao.verify();
	}

	@Test
	@DisplayName("확인되지 않은 이메일은 저장하지 않는다")
	void ignoresUnverifiedEmail() {
		expectTokenInfo(1);
		expectUser("""
			{"id":123,"kakao_account":{"email":"a@example.com","is_email_valid":true,"is_email_verified":false}}""");

		assertThat(client.getUserByAccessToken("kakao-token").email()).isNull();
	}

	@Test
	@DisplayName("만료된 코드는 로그인 실패, 우리 키가 틀린 것은 서버 문제로 구분한다")
	void separatesUserFaultFromConfigurationError() {
		kakao.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
		kakao.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

		assertError(() -> client.getUserByCode("expired", REDIRECT_URI), AuthErrorCode.KAKAO_LOGIN_FAILED);
		assertError(() -> client.getUserByCode("code", REDIRECT_URI), AuthErrorCode.KAKAO_UNAVAILABLE);
	}

	@Test
	@DisplayName("잘못된 앱 토큰은 로그인 실패, 카카오 장애와 연결 실패는 서버 문제로 구분한다")
	void separatesInvalidTokenFromOutage() {
		kakao.expect(requestTo(TOKEN_INFO_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
		kakao.expect(requestTo(TOKEN_INFO_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		kakao.expect(requestTo(TOKEN_INFO_URL)).andRespond(withException(new IOException("timeout")));

		assertError(() -> client.getUserByAccessToken("bad"), AuthErrorCode.KAKAO_LOGIN_FAILED);
		assertError(() -> client.getUserByAccessToken("token"), AuthErrorCode.KAKAO_UNAVAILABLE);
		assertError(() -> client.getUserByAccessToken("token"), AuthErrorCode.KAKAO_UNAVAILABLE);
	}

	@Test
	@DisplayName("카카오 설정이 없으면 카카오를 부르지 않고 쓸 수 없다고 알린다")
	void notConfigured() {
		KakaoClient notConfigured = new KakaoClient(properties("", "", null), builder);

		assertError(() -> notConfigured.getUserByCode("code", REDIRECT_URI), AuthErrorCode.KAKAO_UNAVAILABLE);
		assertError(() -> notConfigured.getUserByAccessToken("token"), AuthErrorCode.KAKAO_UNAVAILABLE);
	}

	private static KakaoProperties properties(String restApiKey, String clientSecret, Long appId) {
		return new KakaoProperties(restApiKey, clientSecret, appId,
			URI.create(TOKEN_URL), URI.create(TOKEN_INFO_URL), URI.create(USER_URL));
	}

	private void expectTokenInfo(long appId) {
		kakao.expect(requestTo(TOKEN_INFO_URL)).andExpect(header("Authorization", "Bearer kakao-token"))
			.andRespond(withSuccess("{\"id\":123,\"app_id\":" + appId + "}", MediaType.APPLICATION_JSON));
	}

	private void expectUser(String body) {
		kakao.expect(requestTo(USER_URL)).andExpect(header("Authorization", "Bearer kakao-token"))
			.andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
	}

	private static void assertError(ThrowingCallable call, AuthErrorCode expected) {
		assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class,
			e -> assertThat(e.getErrorCode()).isEqualTo(expected));
	}
}
