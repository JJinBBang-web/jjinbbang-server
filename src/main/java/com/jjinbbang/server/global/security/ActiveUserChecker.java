package com.jjinbbang.server.global.security;

/**
 * 토큰의 회원이 지금도 서비스를 쓸 수 있는지 확인한다.
 *
 * <p>{@code global} 이 {@code domain} 을 참조하지 않도록 인터페이스만 두고, 구현은 회원 도메인이 한다.
 */
public interface ActiveUserChecker {

	boolean isActive(Long userId);
}
