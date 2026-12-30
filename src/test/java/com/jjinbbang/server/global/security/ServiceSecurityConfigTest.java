package com.jjinbbang.server.global.security;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jjinbbang.server.admin.administrator.config.AdminSecurityConfig;
import com.jjinbbang.server.admin.administrator.repository.AdminRepository;
import com.jjinbbang.server.admin.administrator.security.AdminAccessDeniedHandler;
import com.jjinbbang.server.admin.administrator.security.AdminAuthenticationEntryPoint;
import com.jjinbbang.server.admin.administrator.security.AdminOidcUserService;
import com.jjinbbang.server.admin.administrator.security.AdminSessionValidationFilter;

/** 운영처럼 관리자 OIDC 설정까지 켠 상태에서 두 보안 설정이 서로 침범하지 않는지 확인한다. */
@WebMvcTest(controllers = ServiceSecurityConfigTest.TestController.class,
	properties = "app.auth.oidc-enabled=true")
@ActiveProfiles("test")
@Import({
	ServiceSecurityConfig.class, JwtConfig.class, SecurityErrorResponseWriter.class,
	AdminSecurityConfig.class, AdminAuthenticationEntryPoint.class, AdminAccessDeniedHandler.class,
	AdminSessionValidationFilter.class, ServiceSecurityConfigTest.TestBeans.class
})
@DisplayName("사용자 API 보안 설정")
class ServiceSecurityConfigTest {

	private static final String USER_LOGIN_REQUIRED = "로그인이 필요합니다.";
	private static final String ADMIN_LOGIN_REQUIRED = "관리자 로그인이 필요합니다.";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtEncoder jwtEncoder;

	@MockitoBean
	private ActiveUserChecker activeUserChecker;

	@BeforeEach
	void activeUser() {
		given(activeUserChecker.isActive(7L)).willReturn(true);
	}

	@Test
	@DisplayName("유효한 토큰이면 컨트롤러가 회원 ID를 받고 세션은 만들지 않는다")
	void validToken() throws Exception {
		mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, bearer(JwtConfig.ISSUER, 60)))
			.andExpect(status().isOk())
			.andExpect(content().string("7"))
			.andExpect(request().sessionAttributeDoesNotExist("SPRING_SECURITY_CONTEXT"));
	}

	@Test
	@DisplayName("CSRF 토큰 없이도 토큰만으로 쓰기 요청을 할 수 있다")
	void postWithoutCsrf() throws Exception {
		mockMvc.perform(post("/api/test/me").header(HttpHeaders.AUTHORIZATION, bearer(JwtConfig.ISSUER, 60)))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("토큰이 없으면 공통 에러 형식으로 401을 준다")
	void missingToken() throws Exception {
		mockMvc.perform(get("/api/test/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(401))
			.andExpect(jsonPath("$.errorCode").value("AUTHENTICATION_REQUIRED"))
			.andExpect(jsonPath("$.message").value(USER_LOGIN_REQUIRED));
	}

	@Test
	@DisplayName("만료됐거나 발급자가 다르거나 깨진 토큰이면 401을 준다")
	void invalidToken() throws Exception {
		for (String header : new String[] {bearer(JwtConfig.ISSUER, -120), bearer("other", 60), "Bearer broken"}) {
			mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, header))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(USER_LOGIN_REQUIRED));
		}
	}

	@Test
	@DisplayName("토큰이 유효해도 탈퇴했거나 없는 회원이면 401을 준다")
	void inactiveUser() throws Exception {
		given(activeUserChecker.isActive(7L)).willReturn(false);

		mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, bearer(JwtConfig.ISSUER, 60)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("AUTHENTICATION_REQUIRED"))
			.andExpect(jsonPath("$.message").value(USER_LOGIN_REQUIRED));
	}

	@Test
	@DisplayName("사용자 토큰으로는 관리자 API에 들어갈 수 없다")
	void userTokenCannotAccessAdmin() throws Exception {
		mockMvc.perform(get("/api/admin/test").header(HttpHeaders.AUTHORIZATION, bearer(JwtConfig.ISSUER, 60)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.message").value(ADMIN_LOGIN_REQUIRED));
	}

	@Test
	@DisplayName("관리자 API는 기존처럼 관리자 권한으로 들어가고 쓰기에는 CSRF 토큰이 필요하다")
	void adminKeepsExistingBehavior() throws Exception {
		var admin = oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));

		mockMvc.perform(get("/api/admin/test").with(admin))
			.andExpect(status().isOk())
			.andExpect(content().string("admin"));
		mockMvc.perform(post("/api/admin/test").with(admin))
			.andExpect(status().isForbidden());
		verifyNoInteractions(activeUserChecker);
	}

	private String bearer(String issuer, long expiresInSeconds) {
		Instant expiresAt = Instant.now().plusSeconds(expiresInSeconds);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(issuer)
			.subject("7")
			.issuedAt(expiresAt.minusSeconds(1800))
			.expiresAt(expiresAt)
			.build();
		return "Bearer " + jwtEncoder.encode(
			JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
	}

	@RestController
	static class TestController {

		@GetMapping("/api/test/me")
		String me(@CurrentUser Long userId) {
			return userId.toString();
		}

		@PostMapping("/api/test/me")
		String write(@CurrentUser Long userId) {
			return userId.toString();
		}

		@GetMapping("/api/admin/test")
		String admin() {
			return "admin";
		}

		@PostMapping("/api/admin/test")
		String adminWrite() {
			return "admin";
		}
	}

	@TestConfiguration
	static class TestBeans {

		@Bean
		TestController testController() {
			return new TestController();
		}

		@Bean
		AdminRepository adminRepository() {
			return mock(AdminRepository.class);
		}

		@Bean
		AdminOidcUserService adminOidcUserService() {
			return mock(AdminOidcUserService.class);
		}

		@Bean
		ClientRegistrationRepository clientRegistrationRepository() {
			return new InMemoryClientRegistrationRepository(ClientRegistration.withRegistrationId("authentik")
				.clientId("test")
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
				.redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
				.authorizationUri("https://sso.example.com/authorize")
				.tokenUri("https://sso.example.com/token")
				.jwkSetUri("https://sso.example.com/jwks")
				.scope("openid")
				.build());
		}
	}
}
