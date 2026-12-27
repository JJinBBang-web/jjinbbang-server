package com.jjinbbang.server.domain.user.entity;

import java.time.LocalDateTime;

import com.jjinbbang.server.domain.common.entity.University;
import com.jjinbbang.server.domain.user.type.Provider;
import com.jjinbbang.server.domain.user.type.VerificationStatus;
import com.jjinbbang.server.global.persistence.SoftDeleteEntity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
	name = "users",
	uniqueConstraints = {
		@UniqueConstraint(
			name = "uk_users_provider_identity",
			columnNames = {"provider", "provider_id"}
		),
		@UniqueConstraint(
			name = "uk_users_university_email_hmac",
			columnNames = "university_email_hmac"
		)
	}
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends SoftDeleteEntity {

	private static final String DEFAULT_NICKNAME = "익명의 찐빵이";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 가입할 때는 학교를 모르므로 학교 인증을 마칠 때까지 null이다. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "university_id")
	private University university;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Provider provider;

	@Column(name = "provider_id", nullable = false, length = 100)
	private String providerId;

	/** 소셜 계정 이메일. 제공에 동의하지 않은 사용자는 null이다. */
	@Column
	private String email;

	@Column(nullable = false, length = 20)
	private String nickname = DEFAULT_NICKNAME;

	@Column(name = "student_number", length = 50)
	private String studentNumber;

	@Column(name = "university_email")
	private String universityEmail;

	/** 같은 웹메일로 여러 계정이 인증하는 것을 막는 값. 웹메일 원문 대신 저장한다. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(name = "university_email_hmac", length = 64)
	private String universityEmailHmac;

	@Column(name = "admission_certificate", length = 2048)
	private String admissionCertificate;

	@Enumerated(EnumType.STRING)
	@Column(name = "verification_status", nullable = false, length = 20)
	private VerificationStatus verificationStatus;

	@Column(name = "certificate_upload_date")
	private LocalDateTime certificateUploadDate;

	/** 소셜 로그인으로 가입한다. 학교는 비어 있고 미인증 상태로 시작한다. */
	public static User create(Provider provider, String providerId, String email) {
		User user = new User();
		user.provider = provider;
		user.providerId = providerId;
		user.email = email;
		user.verificationStatus = VerificationStatus.UNVERIFIED;
		return user;
	}

	/** 소속 학교 이름. 학교 인증 전이면 null이다. */
	public String getUniversityName() {
		return university == null ? null : university.getName();
	}

	/** 승인된 합격증명서 정보를 사용자 인증 상태에 반영한다. */
	public void approveAdmissionCertificate(String certificateUrl, LocalDateTime uploadedAt) {
		admissionCertificate = certificateUrl;
		verificationStatus = VerificationStatus.NEW_STUDENT_VERIFIED;
		certificateUploadDate = uploadedAt;
	}

	/** 반려된 증명서가 사용자 인증 정보에 남지 않도록 미인증 상태로 초기화한다. */
	public void rejectAdmissionCertificate() {
		admissionCertificate = null;
		verificationStatus = VerificationStatus.UNVERIFIED;
		certificateUploadDate = null;
	}
}
