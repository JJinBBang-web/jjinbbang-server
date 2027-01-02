package com.jjinbbang.server.domain.user.id;

import java.io.Serializable;

import com.jjinbbang.server.domain.user.type.AgreementType;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Embeddable
@EqualsAndHashCode
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class UserAgreementId implements Serializable {

	@Column(name = "user_id")
	private Long userId;

	@Enumerated(EnumType.STRING)
	@Column(length = 20)
	private AgreementType type;

	public static UserAgreementId of(Long userId, AgreementType type) {
		return new UserAgreementId(userId, type);
	}
}
