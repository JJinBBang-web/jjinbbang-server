package com.jjinbbang.server.domain.auth.repository;

import com.jjinbbang.server.domain.auth.type.ClientType;
import com.jjinbbang.server.domain.user.type.Provider;

/** 소셜 로그인은 했지만 약관에 동의하지 않은 사용자. 아직 회원이 아니다. */
public record PendingSignup(Provider provider, String providerId, String email, ClientType client) {
}
