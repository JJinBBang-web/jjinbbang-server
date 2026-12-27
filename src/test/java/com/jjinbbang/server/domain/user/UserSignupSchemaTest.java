package com.jjinbbang.server.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.jjinbbang.server.admin.verification.dto.response.AdmissionCertificateListResponse;
import com.jjinbbang.server.admin.verification.dto.response.AdmissionCertificateResponse;
import com.jjinbbang.server.admin.verification.entity.AdmissionCertificate;
import com.jjinbbang.server.admin.verification.repository.AdmissionCertificateRepository;
import com.jjinbbang.server.admin.verification.type.AdmissionCertificateStatus;
import com.jjinbbang.server.domain.user.entity.User;
import com.jjinbbang.server.domain.user.entity.UserAgreement;
import com.jjinbbang.server.domain.user.id.UserAgreementId;
import com.jjinbbang.server.domain.user.type.AgreementType;
import com.jjinbbang.server.domain.user.type.Provider;

import jakarta.persistence.EntityManager;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@Transactional
@DisplayName("회원 가입 스키마")
class UserSignupSchemaTest {

	@Container
	@ServiceConnection
	static final MySQLContainer mysql = new MySQLContainer(DockerImageName.parse("mysql:8.4"));

	@Autowired
	EntityManager entityManager;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	AdmissionCertificateRepository admissionCertificateRepository;

	@Test
	@DisplayName("학교 없이 가입한 사용자와 약관 동의를 저장하고 다시 읽는다")
	void 학교_없이_가입하고_약관_동의를_저장한다() {
		// given
		LocalDateTime agreedAt = LocalDateTime.of(2026, 12, 27, 10, 0);
		User user = User.create(Provider.KAKAO, "signup-user", "user@example.com");
		entityManager.persist(user);
		entityManager.persist(UserAgreement.create(user, AgreementType.TERMS_OF_SERVICE, true, agreedAt));
		entityManager.persist(UserAgreement.create(user, AgreementType.MARKETING, false, agreedAt));

		// when
		entityManager.flush();
		entityManager.clear();

		// then
		User savedUser = entityManager.find(User.class, user.getId());
		assertThat(savedUser.getUniversity()).isNull();
		assertThat(savedUser.getEmail()).isEqualTo("user@example.com");

		UserAgreement marketing = entityManager.find(
			UserAgreement.class, UserAgreementId.of(user.getId(), AgreementType.MARKETING));
		assertThat(marketing.getType()).isEqualTo(AgreementType.MARKETING);
		assertThat(marketing.isAgreed()).isFalse();
		assertThat(marketing.getAgreedAt()).isEqualTo(agreedAt);
		assertThat(marketing.getUser().getId()).isEqualTo(user.getId());
	}

	@Test
	@DisplayName("웹메일 HMAC은 비어 있으면 여러 명, 값이 있으면 한 명만 가질 수 있다")
	void 웹메일_HMAC은_중복될_수_없다() {
		// given — 두 사용자 모두 HMAC이 비어 있는 상태로 저장된다
		Long first = persistUser("hmac-user-1");
		Long second = persistUser("hmac-user-2");
		String hmac = "a".repeat(64);
		String sql = "UPDATE users SET university_email_hmac = ? WHERE id = ?";
		jdbcTemplate.update(sql, hmac, first);

		// when & then
		assertThatThrownBy(() -> jdbcTemplate.update(sql, hmac, second))
			.isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining("uk_users_university_email_hmac");
	}

	@Test
	@DisplayName("학교 인증 전인 사용자의 합격증도 관리자 목록과 상세에 학교 이름 null로 나온다")
	void 학교가_없는_사용자의_합격증을_조회한다() {
		// given
		Long userId = persistUser("certificate-user");
		jdbcTemplate.update(
			"INSERT INTO admission_certificates (user_id, url, status) VALUES (?, ?, 'PENDING')",
			userId, "https://example.com/certificate.png");
		entityManager.clear();

		// when
		Page<AdmissionCertificate> page = admissionCertificateRepository.findAllByStatus(
			AdmissionCertificateStatus.PENDING, PageRequest.of(0, 10));

		// then
		assertThat(page.getContent()).hasSize(1);
		assertThat(AdmissionCertificateListResponse.from(page, Set.of()).certificateList().getFirst().schoolName())
			.isNull();

		entityManager.clear();
		AdmissionCertificate detail = admissionCertificateRepository
			.findDetailById(page.getContent().getFirst().getId()).orElseThrow();
		assertThat(AdmissionCertificateResponse.from(detail, null).schoolName()).isNull();
	}

	private Long persistUser(String providerId) {
		User user = User.create(Provider.KAKAO, providerId, null);
		entityManager.persist(user);
		entityManager.flush();
		return user.getId();
	}
}
