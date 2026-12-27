package com.jjinbbang.server.domain.user.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;

import com.jjinbbang.server.domain.common.entity.University;
import com.jjinbbang.server.domain.user.type.Provider;
import com.jjinbbang.server.domain.user.type.VerificationStatus;

@DisplayName("User")
class UserTest {

	@Test
	@DisplayName("가입하면 학교 없이 미인증 상태와 기본 닉네임으로 시작한다")
	void 가입하면_학교_없이_시작한다() {
		// when
		User user = User.create(Provider.KAKAO, "kakao-1", "user@example.com");

		// then
		assertThat(user.getProvider()).isEqualTo(Provider.KAKAO);
		assertThat(user.getProviderId()).isEqualTo("kakao-1");
		assertThat(user.getEmail()).isEqualTo("user@example.com");
		assertThat(user.getNickname()).isEqualTo("익명의 찐빵이");
		assertThat(user.getVerificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
		assertThat(user.getUniversity()).isNull();
	}

	@Test
	@DisplayName("학교 이름은 학교가 없으면 null, 있으면 그 이름이다")
	void 학교_이름은_학교가_없으면_null이다() {
		// given
		User user = User.create(Provider.KAKAO, "kakao-1", null);
		University university = BeanUtils.instantiateClass(University.class);
		ReflectionTestUtils.setField(university, "name", "경상국립대학교");

		// when & then
		assertThat(user.getUniversityName()).isNull();
		ReflectionTestUtils.setField(user, "university", university);
		assertThat(user.getUniversityName()).isEqualTo("경상국립대학교");
	}
}
