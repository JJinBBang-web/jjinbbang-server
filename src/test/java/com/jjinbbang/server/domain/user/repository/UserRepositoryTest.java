package com.jjinbbang.server.domain.user.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
@Transactional
@DisplayName("UserRepository")
class UserRepositoryTest {

	@Container
	@ServiceConnection
	static final MySQLContainer mysql = new MySQLContainer(DockerImageName.parse("mysql:8.4"));

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	UserRepository userRepository;

	@Test
	@DisplayName("탈퇴하지 않은 회원만 활성 회원으로 본다")
	void existsByIdAndDeletedAtIsNull() {
		// given
		Long active = insertUser("active");
		Long withdrawn = insertUser("withdrawn");
		jdbcTemplate.update("UPDATE users SET deleted_at = NOW(6) WHERE id = ?", withdrawn);

		// when & then
		assertThat(userRepository.existsByIdAndDeletedAtIsNull(active)).isTrue();
		assertThat(userRepository.existsByIdAndDeletedAtIsNull(withdrawn)).isFalse();
		assertThat(userRepository.existsByIdAndDeletedAtIsNull(withdrawn + 1000)).isFalse();
	}

	private Long insertUser(String providerId) {
		jdbcTemplate.update("INSERT INTO universities (name, logo) VALUES (?, ?)",
			"부산대학교", "https://example.com/logo.png");
		Long universityId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
		jdbcTemplate.update("""
			INSERT INTO users (university_id, provider, provider_id, verification_status)
			VALUES (?, 'KAKAO', ?, 'UNVERIFIED')
			""", universityId, providerId);
		return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}
}
