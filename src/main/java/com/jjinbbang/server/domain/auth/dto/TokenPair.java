package com.jjinbbang.server.domain.auth.dto;

public record TokenPair(String accessToken, String refreshToken) {
}
