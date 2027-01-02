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
			.filter(this::hasAgreedToRequired);
	}

	/**
	 * 회원이 없으면 만들고 약관 동의를 저장한다. 회원이 있으면 필수 약관 동의가 끝나지 않았을 때만 저장한다.
	 * 이미 가입을 마친 회원의 동의 기록은 늦게 도착한 중복 요청이 바꾸지 않는다.
	 */
	public Long signUp(Provider provider, String providerId, String email, Map<AgreementType, Boolean> agreements) {
		if (!AgreementType.hasAllRequired(agreements)) {
			throw UserErrorCode.REQUIRED_AGREEMENT_MISSING.exception();
		}
		try {
			return createOrAgree(provider, providerId, email, agreements);
		} catch (DataIntegrityViolationException e) {
			// 같은 계정이 동시에 가입해 먼저 저장됐다. 실패한 트랜잭션은 다시 쓸 수 없으므로
			// 새 트랜잭션에서 그 회원을 찾아 이어서 처리한다.
			return createOrAgree(provider, providerId, email, agreements);
		}
	}

	private Long createOrAgree(
		Provider provider, String providerId, String email, Map<AgreementType, Boolean> agreements
	) {
		// 회원 조회는 아래 트랜잭션에 넣지 않는다. 잠그기 전에 일반 조회를 하면 MySQL(REPEATABLE READ)이
		// 그 시점의 데이터를 계속 보여 줘서, 잠금을 기다리는 동안 저장된 동의를 놓친다.
		Optional<User> existing = findUser(provider, providerId);
		if (existing.isPresent()) {
			return transaction.execute(status -> agreeIfIncomplete(existing.get().getId(), agreements));
		}
		return transaction.execute(status ->
			saveAgreements(userRepository.save(User.create(provider, providerId, email)), agreements));
	}

	private Long agreeIfIncomplete(Long userId, Map<AgreementType, Boolean> agreements) {
		User user = userRepository.findByIdForUpdate(userId).orElseThrow();
		rejectWithdrawn(user);
		return hasAgreedToRequired(userId) ? userId : saveAgreements(user, agreements);
	}

	private Long saveAgreements(User user, Map<AgreementType, Boolean> agreements) {
		LocalDateTime now = LocalDateTime.now();
		userAgreementRepository.saveAll(Arrays.stream(AgreementType.values())
			.map(type -> UserAgreement.create(user, type, Boolean.TRUE.equals(agreements.get(type)), now))
			.toList());
		return user.getId();
	}

	private boolean hasAgreedToRequired(Long userId) {
		return userAgreementRepository.countAgreed(userId, AgreementType.REQUIRED) == AgreementType.REQUIRED.size();
	}

	private Optional<User> findUser(Provider provider, String providerId) {
		Optional<User> user = userRepository.findByProviderAndProviderId(provider, providerId);
		user.ifPresent(UserAccountService::rejectWithdrawn);
		return user;
	}

	/** 탈퇴한 회원의 행은 유예 기간이 끝나 정리될 때까지 남아 있다. 그동안은 로그인과 재가입을 막는다. */
	private static void rejectWithdrawn(User user) {
		if (user.isDeleted()) {
			throw UserErrorCode.WITHDRAWN_USER.exception();
		}
	}
}
