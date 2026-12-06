package br.com.fiapx.auth.domain.user;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Usuário da plataforma. Objeto de domínio puro: não conhece JPA nem Spring.
 *
 * <p>O e-mail é normalizado (trim + minúsculas) na criação, para que o login não dependa de como o
 * usuário digitou o endereço.
 */
public record User(UUID id, String name, String email, String passwordHash, Instant createdAt) {
	public User {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(passwordHash, "passwordHash");
		Objects.requireNonNull(createdAt, "createdAt");
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("O nome é obrigatório");
		}
		email = normalizeEmail(email);
		name = name.trim();
	}

	public static User create(String name, String email, String passwordHash, Instant now) {
		return new User(UUID.randomUUID(), name, email, passwordHash, now);
	}

	public static String normalizeEmail(String email) {
		if (email == null || email.isBlank()) {
			throw new IllegalArgumentException("O e-mail é obrigatório");
		}
		return email.trim().toLowerCase(Locale.ROOT);
	}
}
