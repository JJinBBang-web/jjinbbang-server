package com.jjinbbang.server.domain.user.entity;

import java.time.LocalDateTime;

import com.jjinbbang.server.domain.user.id.UserAgreementId;
import com.jjinbbang.server.domain.user.type.AgreementType;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 사용자가 약관 하나에 동의하거나 거부한 현재 상태. 사용자와 약관 종류마다 한 행이다. */
@Getter
@Entity
@Table(name = "user_agreements")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAgreement {

	@EmbeddedId
	private UserAgreementId id;

	@MapsId("userId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(nullable = false)
	private boolean agreed;

	/** 마지막으로 동의 또는 철회한 일시. */
	@Column(name = "agreed_at", nullable = false)
	private LocalDateTime agreedAt;

	public static UserAgreement create(User user, AgreementType type, boolean agreed, LocalDateTime agreedAt) {
		UserAgreement agreement = new UserAgreement();
		agreement.id = UserAgreementId.of(user.getId(), type);
		agreement.user = user;
		agreement.agreed = agreed;
		agreement.agreedAt = agreedAt;
		return agreement;
	}

	public AgreementType getType() {
		return id.getType();
	}
}
