package com.jjinbbang.server.global.security;

import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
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
@EnableConfigurationProperties(WebClientProperties.class)
@RequiredArgsConstructor
public class ServiceSecurityConfig implements WebMvcConfigurer {

	private static final String AUTH_API = "/api/auth/**";

	private final SecurityErrorResponseWriter responseWriter;
	private final ActiveUserChecker activeUserChecker;
	private final WebClientProperties webClientProperties;

	@Bean
	@Order(1)
	SecurityFilterChain serviceSecurityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder) throws Exception {
		AuthenticationEntryPoint entryPoint = (request, response, exception) ->
			responseWriter.write(response, GlobalErrorCode.AUTHENTICATION_REQUIRED);
		AccessDeniedHandler accessDeniedHandler = (request, response, exception) ->
			responseWriter.write(response, GlobalErrorCode.ACCESS_DENIED);

		http
			.securityMatcher(serviceApi())
			.cors(cors -> cors.configurationSource(new WebClientCorsConfigurationSource(webClientProperties)))
			.authorizeHttpRequests(authorize -> authorize
				.requestMatchers(AUTH_API).permitAll()
				// 로그인 없이 여는 API 는 이 줄 위에 requestMatchers(...).permitAll() 로 추가한다.
				.anyRequest().authenticated()
			)
			.oauth2ResourceServer(resourceServer -> resourceServer
				.bearerTokenResolver(bearerTokenResolver())
				.jwt(jwt -> jwt
					.decoder(jwtDecoder)
					.jwtAuthenticationConverter(new ActiveUserAuthenticationConverter(activeUserChecker))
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

	/**
	 * 인증 API 에서는 액세스 토큰을 보지 않는다. 만료된 토큰이 헤더에 붙어 와도 재발급과
	 * 로그아웃이 401 로 막히지 않게 하기 위해서다.
	 */
	private static BearerTokenResolver bearerTokenResolver() {
		RequestMatcher authApi = PathPatternRequestMatcher.withDefaults().matcher(AUTH_API);
		BearerTokenResolver delegate = new DefaultBearerTokenResolver();
		return request -> authApi.matches(request) ? null : delegate.resolve(request);
	}

	private static RequestMatcher serviceApi() {
		PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
		return new AndRequestMatcher(
			paths.matcher("/api/**"),
			new NegatedRequestMatcher(paths.matcher("/api/admin/**"))
		);
	}
}
