package com.jjinbbang.server.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import com.jjinbbang.server.global.error.BusinessException;
import com.jjinbbang.server.global.error.GlobalErrorCode;

@DisplayName("비로그인 상태의 @CurrentUser")
class CurrentUserArgumentResolverTest {

	private final CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver();

	@BeforeEach
	void anonymous() {
		SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
			"key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
	}

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	@Test
	@DisplayName("기본값이면 로그인이 필요하다는 에러를 던진다")
	void required() throws Exception {
		assertThatThrownBy(() -> resolver.resolveArgument(parameter("required"), null, null, null))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(GlobalErrorCode.AUTHENTICATION_REQUIRED));
	}

	@Test
	@DisplayName("required = false 이면 null 을 준다")
	void optional() throws Exception {
		assertThat(resolver.resolveArgument(parameter("optional"), null, null, null)).isNull();
	}

	private static MethodParameter parameter(String method) throws NoSuchMethodException {
		return new MethodParameter(Samples.class.getDeclaredMethod(method, Long.class), 0);
	}

	private static class Samples {

		void required(@CurrentUser Long userId) {
		}

		void optional(@CurrentUser(required = false) Long userId) {
		}
	}
}
