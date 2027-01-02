package com.jjinbbang.server.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.jayway.jsonpath.JsonPath;
import com.jjinbbang.server.domain.auth.client.KakaoClient;
import com.jjinbbang.server.domain.auth.client.KakaoUser;

import jakarta.servlet.http.Cookie;

/** 카카오만 가짜로 두고, 요청부터 DB 까지 로그인과 가입 전체 흐름을 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@DisplayName("카카오 로그인과 가입 흐름")
class AuthFlowTest {

	private static final String COOKIE = "JJINBBANG_REFRESH_TOKEN";
	private static final String ALL_REQUIRED =
		"{\"AGE_14\":true,\"TERMS_OF_SERVICE\":true,\"PRIVACY_POLICY\":true}";
	private static final String ALL_WITH_MARKETING =
		"{\"AGE_14\":true,\"TERMS_OF_SERVICE\":true,\"PRIVACY_POLICY\":true,\"MARKETING\":true}";
	/** 로그인이 필요한 없는 주소. 인증을 통과하면 404, 못 하면 401 이다. */
	private static final String PROTECTED = "/api/not-exists";

	@Container
	@ServiceConnection
	static final MySQLContainer mysql = new MySQLContainer(DockerImageName.parse("mysql:8.4"));

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@MockitoBean
	KakaoClient kakaoClient;

	@BeforeEach
	void setUp() {
		jdbcTemplate.update("DELETE FROM user_agreements");
		jdbcTemplate.update("DELETE FROM users");
		given(kakaoClient.getUserByCode("code", "https://www.example.com/callback"))
			.willReturn(new KakaoUser("123", "a@example.com"));
		given(kakaoClient.getUserByAccessToken("kakao-token")).willReturn(new KakaoUser("123", null));
	}

	@Test
	@DisplayName("웹: 처음 로그인하면 약관에 동의한 뒤에 회원이 되고, 쿠키로 재발급과 로그아웃을 한다")
	void webFlow() throws Exception {
		// 처음 로그인: 회원을 만들지 않는다
		String signupToken = read(webLogin()
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("TERMS_REQUIRED"))
			.andExpect(jsonPath("$.data.accessToken").doesNotExist())
			.andExpect(cookie().doesNotExist(COOKIE)), "$.data.signupToken");
		assertThat(count("users")).isZero();

		// 필수 약관이 빠지면 거절하고, 같은 임시 토큰으로 다시 시도할 수 있다
		signUp(signupToken, "{\"AGE_14\":true,\"TERMS_OF_SERVICE\":true}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("REQUIRED_AGREEMENT_MISSING"));

		// 가입: 리프레시 토큰은 쿠키로만 준다
		ResultActions signedUp = signUp(signupToken, ALL_REQUIRED)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.refreshToken").doesNotExist())
			.andExpect(cookie().httpOnly(COOKIE, true))
			.andExpect(cookie().secure(COOKIE, true))
			.andExpect(cookie().sameSite(COOKIE, "Lax"))
			.andExpect(cookie().path(COOKIE, "/api/auth"));
		assertThat(jdbcTemplate.queryForObject("SELECT email FROM users", String.class)).isEqualTo("a@example.com");
		assertThat(jdbcTemplate.queryForObject(
			"SELECT agreed FROM user_agreements WHERE type = 'MARKETING'", Boolean.class)).isFalse();
		assertThat(count("user_agreements")).isEqualTo(4);
		assertAuthenticated(read(signedUp, "$.data.accessToken"));

		// 임시 토큰은 다시 쓸 수 없다
		signUp(signupToken, ALL_REQUIRED)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_SIGNUP_TOKEN"));

		// 두 번째 로그인부터는 바로 로그인된다
		webLogin()
			.andExpect(jsonPath("$.data.status").value("LOGGED_IN"))
			.andExpect(jsonPath("$.data.refreshToken").doesNotExist())
			.andExpect(cookie().exists(COOKIE));

		// 만료된 액세스 토큰이 헤더에 붙어 와도 재발급된다
		Cookie refreshCookie = signedUp.andReturn().getResponse().getCookie(COOKIE);
		MockHttpServletResponse refreshed = mockMvc.perform(post("/api/auth/refresh")
				.cookie(refreshCookie).header("Authorization", "Bearer expired"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.refreshToken").doesNotExist())
			.andReturn().getResponse();
		Cookie newCookie = refreshed.getCookie(COOKIE);
		assertThat(newCookie.getValue()).isNotEqualTo(refreshCookie.getValue());

		// 로그아웃하면 쿠키를 지우고 더는 재발급되지 않는다
		mockMvc.perform(post("/api/auth/logout").cookie(newCookie))
			.andExpect(status().isOk())
			.andExpect(cookie().maxAge(COOKIE, 0));
		mockMvc.perform(post("/api/auth/refresh").cookie(newCookie))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_REFRESH_TOKEN"));
	}

	@Test
	@DisplayName("앱: 리프레시 토큰을 본문으로 주고받고 쿠키는 쓰지 않는다")
	void appFlow() throws Exception {
		String signupToken = read(appLogin()
			.andExpect(jsonPath("$.data.status").value("TERMS_REQUIRED")), "$.data.signupToken");

		String refreshToken = read(signUp(signupToken, ALL_REQUIRED)
			.andExpect(status().isOk())
			.andExpect(cookie().doesNotExist(COOKIE)), "$.data.refreshToken");
		assertThat(jdbcTemplate.queryForObject("SELECT email FROM users", String.class)).isNull();

		String rotated = read(postJson("/api/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}")
			.andExpect(status().isOk())
			.andExpect(cookie().doesNotExist(COOKIE)), "$.data.refreshToken");

		postJson("/api/auth/logout", "{\"refreshToken\":\"" + rotated + "\"}").andExpect(status().isOk());
		postJson("/api/auth/refresh", "{\"refreshToken\":\"" + rotated + "\"}").andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("약관 기록이 없는 기존 회원은 다시 동의를 받고, 회원은 새로 만들지 않는다")
	void existingMemberAgreesAgain() throws Exception {
		// given
		Long userId = insertUser();

		// when
		String signupToken = read(appLogin()
			.andExpect(jsonPath("$.data.status").value("TERMS_REQUIRED")), "$.data.signupToken");
		signUp(signupToken, ALL_REQUIRED).andExpect(status().isOk());

		// then
		assertThat(jdbcTemplate.queryForObject("SELECT id FROM users", Long.class)).isEqualTo(userId);
		appLogin().andExpect(jsonPath("$.data.status").value("LOGGED_IN"));
	}

	@Test
	@DisplayName("이미 가입한 회원이 남은 임시 토큰으로 다시 가입하면 동의 기록은 그대로 두고 로그인만 한다")
	void duplicateSignUpKeepsAgreements() throws Exception {
		// given
		String webToken = read(webLogin(), "$.data.signupToken");
		String appToken = read(appLogin(), "$.data.signupToken");
		signUp(webToken, ALL_WITH_MARKETING).andExpect(status().isOk());
		List<Map<String, Object>> agreements = agreements("123");

		// when
		ResultActions duplicated = signUp(appToken, ALL_REQUIRED).andExpect(status().isOk());

		// then
		assertThat(agreements("123")).hasSize(4).isEqualTo(agreements);
		assertThat(count("users")).isEqualTo(1);
		assertAuthenticated(read(duplicated, "$.data.accessToken"));
		refreshByBody(read(duplicated, "$.data.refreshToken")).andExpect(status().isOk());
	}

	@Test
	@DisplayName("웹과 앱에서 동시에 가입하면 먼저 끝난 요청의 동의 기록이 남는다")
	void concurrentSignUpKeepsFirstAgreements() throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			for (int round = 0; round < 10; round++) {
				// given: 지운 회원과 같은 ID 를 다시 넣으면 DB 잠금이 달라지므로 매번 새 계정을 쓴다
				String kakaoId = "concurrent-" + round;
				given(kakaoClient.getUserByCode("code", "https://www.example.com/callback"))
					.willReturn(new KakaoUser(kakaoId, null));
				given(kakaoClient.getUserByAccessToken("kakao-token")).willReturn(new KakaoUser(kakaoId, null));
				String webToken = read(webLogin(), "$.data.signupToken");
				String appToken = read(appLogin(), "$.data.signupToken");
				CyclicBarrier start = new CyclicBarrier(2);

				// when: 각 요청이 끝난 직후의 동의 기록을 남긴다
				List<Future<List<Map<String, Object>>>> futures = executor.invokeAll(List.of(
					signUpAndReadAgreements(start, webToken, ALL_WITH_MARKETING, kakaoId),
					signUpAndReadAgreements(start, appToken, ALL_REQUIRED, kakaoId)));

				// then: 먼저 끝난 요청이 본 기록이 나중 요청 뒤에도 바뀌지 않는다
				List<Map<String, Object>> agreements = agreements(kakaoId);
				assertThat(agreements).hasSize(4);
				assertThat(futures.get(0).get()).isEqualTo(agreements);
				assertThat(futures.get(1).get()).isEqualTo(agreements);
				assertThat(count("users")).isEqualTo(round + 1);
			}
		}
	}

	@Test
	@DisplayName("쿠키와 본문으로 리프레시 토큰을 함께 보내면 거절하고 두 로그인을 모두 유지한다")
	void rejectsCookieAndBodyTogether() throws Exception {
		// given
		Cookie webCookie = signUp(read(webLogin(), "$.data.signupToken"), ALL_REQUIRED)
			.andReturn().getResponse().getCookie(COOKIE);
		String appToken = read(appLogin(), "$.data.refreshToken");

		// when & then
		for (String path : List.of("/api/auth/refresh", "/api/auth/logout")) {
			mockMvc.perform(post(path).cookie(webCookie)
					.contentType(MediaType.APPLICATION_JSON).content(refreshBody(appToken)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errorCode").value("MULTIPLE_REFRESH_TOKENS"))
				.andExpect(header().doesNotExist("Set-Cookie"));
		}
		mockMvc.perform(post("/api/auth/refresh").cookie(webCookie)).andExpect(status().isOk());
		refreshByBody(appToken).andExpect(status().isOk());
	}

	@Test
	@DisplayName("탈퇴한 회원은 로그인할 수 없고, 가입 도중에 탈퇴해도 막는다")
	void withdrawnUser() throws Exception {
		// given
		insertUser();
		String signupToken = read(appLogin(), "$.data.signupToken");
		jdbcTemplate.update("UPDATE users SET deleted_at = NOW(6)");

		// when & then
		appLogin().andExpect(status().isForbidden()).andExpect(jsonPath("$.errorCode").value("WITHDRAWN_USER"));
		signUp(signupToken, ALL_REQUIRED).andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("탈퇴하면 이미 받은 토큰도 바로 쓸 수 없다")
	void withdrawnUserTokenIsRejected() throws Exception {
		// given
		ResultActions signedUp = signUp(read(appLogin(), "$.data.signupToken"), ALL_REQUIRED);
		String accessToken = read(signedUp, "$.data.accessToken");
		assertAuthenticated(accessToken);

		// when
		jdbcTemplate.update("UPDATE users SET deleted_at = NOW(6)");

		// then
		mockMvc.perform(get(PROTECTED).header("Authorization", "Bearer " + accessToken))
			.andExpect(status().isUnauthorized());
		postJson("/api/auth/refresh", "{\"refreshToken\":\"" + read(signedUp, "$.data.refreshToken") + "\"}")
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("값이 빠졌거나 없는 약관을 보내면 400, 토큰 없이 재발급하면 401을 준다")
	void invalidRequests() throws Exception {
		postJson("/api/auth/kakao", "{\"code\":\"code\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("redirectUri"));
		signUp("token", "{\"UNKNOWN\":true}").andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/auth/logout")).andExpect(status().isOk());
	}

	@Test
	@DisplayName("등록한 프론트 주소에서만 API를 부를 수 있다")
	void cors() throws Exception {
		mockMvc.perform(preflight("https://www.example.com"))
			.andExpect(status().isOk())
			.andExpect(header().string("Access-Control-Allow-Origin", "https://www.example.com"))
			.andExpect(header().string("Access-Control-Allow-Credentials", "true"));
		mockMvc.perform(preflight("https://evil.example.org")).andExpect(status().isForbidden());
	}

	private static RequestBuilder preflight(String origin) {
		return options("/api/auth/refresh").header("Origin", origin)
			.header("Access-Control-Request-Method", "POST")
			.header("Access-Control-Request-Headers", "authorization,content-type");
	}

	private ResultActions webLogin() throws Exception {
		return postJson("/api/auth/kakao",
			"{\"code\":\"code\",\"redirectUri\":\"https://www.example.com/callback\"}");
	}

	private ResultActions appLogin() throws Exception {
		return postJson("/api/auth/kakao/native", "{\"accessToken\":\"kakao-token\"}");
	}

	private ResultActions signUp(String signupToken, String agreements) throws Exception {
		return postJson("/api/auth/signup",
			"{\"signupToken\":\"%s\",\"agreements\":%s}".formatted(signupToken, agreements));
	}

	private Callable<List<Map<String, Object>>> signUpAndReadAgreements(
		CyclicBarrier start, String signupToken, String agreements, String kakaoId
	) {
		return () -> {
			start.await();
			signUp(signupToken, agreements).andExpect(status().isOk());
			return agreements(kakaoId);
		};
	}

	private ResultActions refreshByBody(String refreshToken) throws Exception {
		return postJson("/api/auth/refresh", refreshBody(refreshToken));
	}

	private static String refreshBody(String refreshToken) {
		return "{\"refreshToken\":\"" + refreshToken + "\"}";
	}

	private ResultActions postJson(String path, String body) throws Exception {
		return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private void assertAuthenticated(String accessToken) throws Exception {
		mockMvc.perform(get(PROTECTED).header("Authorization", "Bearer " + accessToken))
			.andExpect(status().isNotFound());
	}

	private static String read(ResultActions result, String path) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
	}

	private List<Map<String, Object>> agreements(String kakaoId) {
		return jdbcTemplate.queryForList("""
			SELECT a.user_id, a.type, a.agreed, a.agreed_at
			FROM user_agreements a JOIN users u ON u.id = a.user_id
			WHERE u.provider_id = ? ORDER BY a.type
			""", kakaoId);
	}

	private int count(String table) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
	}

	private Long insertUser() {
		jdbcTemplate.update(
			"INSERT INTO users (provider, provider_id, verification_status) VALUES ('KAKAO', '123', 'UNVERIFIED')");
		return jdbcTemplate.queryForObject("SELECT id FROM users", Long.class);
	}
}
