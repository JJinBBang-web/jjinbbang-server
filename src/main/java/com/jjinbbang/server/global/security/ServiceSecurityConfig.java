package com.jjinbbang.server.global.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.jjinbbang.server.global.error.GlobalErrorCode;

import lombok.RequiredArgsConstructor;

/**
 * 사용자 API({@code /api/**})의 토큰 인증.
 *
 * <p>관리자 API({@code /api/admin/**})는 여기서 제외한다. 관리자 보안 설정이 나머지 경로를
 * 전부 맡고 있어, 이 체인만 앞에 세우면 관리자 쪽 설정은 바꿀 필요가 없다.
 */
@Configuration
@RequiredArgsConstructor
public class ServiceSecurityConfig implements WebMvcConfigurer {

	private final SecurityErrorResponseWriter responseWriter;
	private final ActiveUserChecker activeUserChecker;

	@Bean
	@Order(1)
	SecurityFilterChain serviceSecurityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
		AuthenticationEntryPoint entryPoint = (request, response, exception) ->
			responseWriter.write(response, GlobalErrorCode.AUTHENTICATION_REQUIRED);
		AccessDeniedHandler accessDeniedHandler = (request, response, exception) ->
			responseWriter.write(response, GlobalErrorCode.ACCESS_DENIED);

		http
			.securityMatcher(serviceApi())
			.authorizeHttpRequests(authorize -> authorize
				// 로그인 없이 여는 API 는 이 줄 위에 requestMatchers(...).permitAll() 로 추가한다.
				.anyRequest().authenticated()
			)
			.oauth2ResourceServer(resourceServer -> resourceServer
				.jwt(jwt -> jwt
					.decoder(jwtDecoder)
					.jwtAuthenticationConverter(this::authenticateActiveUser)
				)
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler)
			)
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler)
			)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			// 브라우저가 자동으로 보내지 않는 Authorization 헤더로 인증하므로 CSRF 토큰이 필요 없다.
			.csrf(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable);

		return http.build();
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(new CurrentUserArgumentResolver());
	}

	/** 서명과 만료를 통과한 토큰이라도, 탈퇴했거나 없는 회원이면 인증 실패(401)로 처리한다. */
	private AbstractAuthenticationToken authenticateActiveUser(Jwt jwt) {
		if (!activeUserChecker.isActive(Long.valueOf(jwt.getSubject()))) {
			throw new InvalidBearerTokenException("Inactive user");
		}
		return new JwtAuthenticationToken(jwt, List.of());
	}

	private static RequestMatcher serviceApi() {
		PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
		return new AndRequestMatcher(
			paths.matcher("/api/**"),
			new NegatedRequestMatcher(paths.matcher("/api/admin/**"))
		);
	}
}
