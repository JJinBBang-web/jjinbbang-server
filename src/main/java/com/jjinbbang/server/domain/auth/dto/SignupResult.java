package com.jjinbbang.server.domain.auth.dto;

import com.jjinbbang.server.domain.auth.type.ClientType;

/** 가입 결과. {@code client} 는 처음 로그인을 시작한 클라이언트다. */
public record SignupResult(ClientType client, TokenPair tokens) {
}
