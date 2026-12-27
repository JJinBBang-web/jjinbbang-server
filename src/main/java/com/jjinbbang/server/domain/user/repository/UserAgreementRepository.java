package com.jjinbbang.server.domain.user.repository;

import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.jjinbbang.server.domain.user.entity.UserAgreement;
import com.jjinbbang.server.domain.user.id.UserAgreementId;
import com.jjinbbang.server.domain.user.type.AgreementType;

public interface UserAgreementRepository extends JpaRepository<UserAgreement, UserAgreementId> {

	@Query("""
		SELECT COUNT(a) FROM UserAgreement a
		WHERE a.user.id = :userId AND a.agreed = true AND a.id.type IN :types
		""")
	long countAgreed(@Param("userId") Long userId, @Param("types") Collection<AgreementType> types);
}
