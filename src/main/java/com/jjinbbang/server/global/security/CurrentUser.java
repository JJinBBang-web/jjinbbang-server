package com.jjinbbang.server.global.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 로그인한 회원의 ID를 컨트롤러 파라미터로 받는다.
 * 예: {@code getMyReviews(@CurrentUser Long userId)}
 */
@Documented
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentUser {

	/** 비로그인도 쓰는 API 는 {@code false} 로 둔다. 로그인하지 않았으면 {@code null} 이 들어온다. */
	boolean required() default true;
}
