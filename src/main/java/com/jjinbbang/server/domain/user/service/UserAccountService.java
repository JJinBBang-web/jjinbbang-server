package com.jjinbbang.server.domain.user.service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.jjinbbang.server.domain.user.entity.User;
import com.jjinbbang.server.domain.user.entity.UserAgreement;
import com.jjinbbang.server.domain.user.exception.UserErrorCode;
import com.jjinbbang.server.domain.user.repository.UserAgreementRepository;
import com.jjinbbang.server.domain.user.repository.UserRepository;
import com.jjinbbang.server.domain.user.type.AgreementType;
import com.jjinbbang.server.domain.user.type.Provider;

import lombok.RequiredArgsConstructor;

/** 소셜 계정으로 회원을 찾고 가입시킨다. */
@Service
@RequiredArgsConstructor
public class UserAccountService {

	private final UserRepository userRepository;
	private final UserAgreementRepository userAgreementRepository;
	private final TransactionTemplate transaction;

	/** 바로 로그인할 수 있는 회원의 ID. 회원이 아니거나 필수 약관 동의 기록이 없으면 비어 있다. */
	@Transactional(readOnly = true)
	public Optional<Long> findLoginableUserId(Provider provider, String providerId) {
		return findUser(provider, providerId)
			.map(User::getId)
			.filter(userId -> userAgreementRepository.countAgreed(userId, AgreementType.REQUIRED)
				== AgreementType.REQUIRED.size());
	}

	/** 약관 동의를 저장한다. 회원이 없으면 만들고, 이미 있으면 동의 기록만 남긴다. */
	public Long signUp(Provider provider, String providerId, String email, Map<AgreementType, Boolean> agreements) {
		if (!AgreementType.hasAllRequired(agreements)) {
			throw UserErrorCode.REQUIRED_AGREEMENT_MISSING.exception();
		}
		try {
			return transaction.execute(status -> save(provider, providerId, email, agreements));
		} catch (DataIntegrityViolationException e) {
			// 같은 계정이 동시에 가입해 먼저 저장됐다. 실패한 트랜잭션은 다시 쓸 수 없으므로
			// 새 트랜잭션에서 그 회원을 찾아 이어서 처리한다.
			return transaction.execute(status -> save(provider, providerId, email, agreements));
		}
	}

	private Long save(Provider provider, String providerId, String email, Map<AgreementType, Boolean> agreements) {
		User user = findUser(provider, providerId)
			.orElseGet(() -> userRepository.save(User.create(provider, providerId, email)));

		LocalDateTime now = LocalDateTime.now();
		userAgreementRepository.saveAll(Arrays.stream(AgreementType.values())
			.map(type -> UserAgreement.create(user, type, Boolean.TRUE.equals(agreements.get(type)), now))
			.toList());
		return user.getId();
	}

	/** 탈퇴한 회원의 행은 유예 기간이 끝나 정리될 때까지 남아 있다. 그동안은 로그인과 재가입을 막는다. */
	private Optional<User> findUser(Provider provider, String providerId) {
		Optional<User> user = userRepository.findByProviderAndProviderId(provider, providerId);
		if (user.isPresent() && user.get().isDeleted()) {
			throw UserErrorCode.WITHDRAWN_USER.exception();
		}
		return user;
	}
}
