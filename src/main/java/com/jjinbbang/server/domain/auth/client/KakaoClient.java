package com.jjinbbang.server.domain.auth.client;

import java.net.URI;
import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.jjinbbang.server.domain.auth.exception.AuthErrorCode;

import lombok.extern.slf4j.Slf4j;

/** 카카오 로그인 서버와 통신한다. 웹과 앱은 확인 방법만 다르고 결과는 같다. */
@Slf4j
@Component
@EnableConfigurationProperties(KakaoProperties.class)
public class KakaoClient {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	private final KakaoProperties properties;
	private final RestClient restClient;

	@Autowired
	public KakaoClient(KakaoProperties properties) {
		this(properties, RestClient.builder().requestFactory(requestFactory()));
		if (!StringUtils.hasText(properties.restApiKey()) || properties.appId() == null) {
			log.warn("카카오 설정이 없어 카카오 로그인을 쓸 수 없습니다.");
		}
	}

	KakaoClient(KakaoProperties properties, RestClient.Builder builder) {
		this.properties = properties;
		this.restClient = builder.build();
	}

	/** 웹: 프론트가 카카오에서 받은 인가 코드로 사용자를 확인한다. */
	public KakaoUser getUserByCode(String code, String redirectUri) {
		requireConfigured(StringUtils.hasText(properties.restApiKey()));

		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("grant_type", "authorization_code");
		form.add("client_id", properties.restApiKey());
		form.add("redirect_uri", redirectUri);
		form.add("code", code);
		if (StringUtils.hasText(properties.clientSecret())) {
			form.add("client_secret", properties.clientSecret());
		}

		// 400 은 만료된 코드 등 요청 문제이고, 401 은 우리 키가 잘못된 것이다.
		TokenResponse token = call(HttpStatus.BAD_REQUEST, () -> restClient.post()
			.uri(properties.tokenUri())
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(form)
			.retrieve()
			.body(TokenResponse.class));
		return getUser(token.accessToken());
	}

	/** 앱: 카카오 SDK 가 받은 액세스 토큰으로 사용자를 확인한다. 다른 앱이 받은 토큰은 거부한다. */
	public KakaoUser getUserByAccessToken(String accessToken) {
		requireConfigured(properties.appId() != null);

		TokenInfoResponse info = get(properties.tokenInfoUri(), accessToken, TokenInfoResponse.class);
		if (!properties.appId().equals(info.appId())) {
			log.warn("다른 앱에서 발급된 카카오 토큰을 거부했습니다. appId={}", info.appId());
			throw AuthErrorCode.KAKAO_LOGIN_FAILED.exception();
		}
		return getUser(accessToken);
	}

	private KakaoUser getUser(String accessToken) {
		UserResponse user = get(properties.userInfoUri(), accessToken, UserResponse.class);
		if (user.id() == null) {
			throw AuthErrorCode.KAKAO_UNAVAILABLE.exception();
		}
		return new KakaoUser(user.id().toString(), user.verifiedEmail());
	}

	private <T> T get(URI uri, String accessToken, Class<T> type) {
		// 여기서는 토큰이 잘못되면 401 이 온다.
		return call(HttpStatus.UNAUTHORIZED, () -> restClient.get()
			.uri(uri)
			.headers(headers -> headers.setBearerAuth(accessToken))
			.retrieve()
			.body(type));
	}

	/** {@code userFault} 상태만 사용자의 로그인 실패로 보고, 나머지는 카카오나 우리 설정의 문제로 본다. */
	private <T> T call(HttpStatus userFault, Supplier<T> request) {
		T body;
		try {
			body = request.get();
		} catch (RestClientResponseException e) {
			HttpStatusCode status = e.getStatusCode();
			if (status.isSameCodeAs(userFault)) {
				log.warn("카카오 로그인 실패: {} {}", status, e.getResponseBodyAsString());
				throw AuthErrorCode.KAKAO_LOGIN_FAILED.exception();
			}
			log.error("카카오 요청 오류: {} {}", status, e.getResponseBodyAsString());
			throw AuthErrorCode.KAKAO_UNAVAILABLE.exception();
		} catch (RestClientException e) {
			log.error("카카오에 연결하지 못했습니다.", e);
			throw AuthErrorCode.KAKAO_UNAVAILABLE.exception();
		}
		if (body == null) {
			throw AuthErrorCode.KAKAO_UNAVAILABLE.exception();
		}
		return body;
	}

	private static void requireConfigured(boolean configured) {
		if (!configured) {
			log.error("카카오 설정이 없습니다.");
			throw AuthErrorCode.KAKAO_UNAVAILABLE.exception();
		}
	}

	private static SimpleClientHttpRequestFactory requestFactory() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(TIMEOUT);
		factory.setReadTimeout(TIMEOUT);
		return factory;
	}

	private record TokenResponse(@JsonProperty("access_token") String accessToken) {
	}

	private record TokenInfoResponse(@JsonProperty("app_id") Long appId) {
	}

	private record UserResponse(Long id, @JsonProperty("kakao_account") Account account) {

		String verifiedEmail() {
			return account != null && account.emailValid() && account.emailVerified() ? account.email() : null;
		}
	}

	private record Account(
		String email,
		@JsonProperty("is_email_valid") boolean emailValid,
		@JsonProperty("is_email_verified") boolean emailVerified
	) {
	}
}
