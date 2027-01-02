package com.jjinbbang.server.domain.auth.client;

/** 카카오가 확인해 준 사용자. 이메일 제공에 동의하지 않았으면 {@code email} 은 {@code null} 이다. */
public record KakaoUser(String id, String email) {
}
