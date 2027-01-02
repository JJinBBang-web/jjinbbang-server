package com.jjinbbang.server.domain.user.repository;

import java.util.Optional;

import com.jjinbbang.server.domain.user.entity.User;
import com.jjinbbang.server.domain.user.type.Provider;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long> {

	/** 같은 사용자의 증명서 처리나 약관 동의가 동시에 진행되지 않도록 사용자 행을 잠근다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT u FROM User u WHERE u.id = :userId")
	Optional<User> findByIdForUpdate(@Param("userId") Long userId);

	/** 탈퇴한 회원도 함께 찾는다. */
	Optional<User> findByProviderAndProviderId(Provider provider, String providerId);

	/** 탈퇴하지 않은 회원인지 확인한다. */
	boolean existsByIdAndDeletedAtIsNull(Long id);
}
