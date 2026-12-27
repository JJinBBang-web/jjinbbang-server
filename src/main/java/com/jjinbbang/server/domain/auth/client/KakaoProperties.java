package com.jjinbbang.server.domain.auth.client;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 카카오 앱 설정.
 *
 * @param restApiKey   REST API 키
 * @param clientSecret 카카오 로그인 클라이언트 시크릿
 * @param appId        앱 ID. 앱 로그인에서 우리 앱이 발급받은 토큰인지 확인하는 데 쓴다
 * @param tokenUri     인가 코드를 토큰으로 바꾸는 주소
 * @param tokenInfoUri 토큰이 어느 앱에서 발급됐는지 확인하는 주소
 * @param userInfoUri  사용자 정보 주소
 */
@ConfigurationProperties("app.kakao")
public record KakaoProperties(
	String restApiKey,
	String clientSecret,
	Long appId,
	URI tokenUri,
	URI tokenInfoUri,
	URI userInfoUri
) {

	/** 설정값이 로그에 찍혀도 키가 나오지 않게 한다. */
	@Override
	public String toString() {
		return "KakaoProperties[appId=%s]".formatted(appId);
	}
}
