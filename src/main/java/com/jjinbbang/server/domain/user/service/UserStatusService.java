package com.jjinbbang.server.domain.user.service;

import org.springframework.stereotype.Service;

import com.jjinbbang.server.domain.user.repository.UserRepository;
import com.jjinbbang.server.global.security.ActiveUserChecker;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserStatusService implements ActiveUserChecker {

	private final UserRepository userRepository;

	@Override
	public boolean isActive(Long userId) {
		return userRepository.existsByIdAndDeletedAtIsNull(userId);
	}
}
