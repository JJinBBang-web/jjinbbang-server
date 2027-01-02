package com.jjinbbang.server.domain.auth;

import org.junit.jupiter.api.DisplayName;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;

/** 같은 흐름을 배포 환경에서 쓰는 Redis 보관소로도 확인한다. */
@TestPropertySource(properties = "app.token.store=redis")
@DisplayName("카카오 로그인과 가입 흐름 (Redis)")
class RedisAuthFlowTest extends AuthFlowTest {

	@Container
	@ServiceConnection(name = "redis")
	static final GenericContainer<?> redis = new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);
}
