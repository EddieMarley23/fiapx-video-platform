package br.com.fiapx.auth.presentation.dto;

import br.com.fiapx.auth.domain.user.User;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String name, String email, Instant createdAt) {
	public static UserResponse from(User user) {
		return new UserResponse(user.id(), user.name(), user.email(), user.createdAt());
	}
}
