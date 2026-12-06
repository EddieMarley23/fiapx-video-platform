package br.com.fiapx.auth.infrastructure.persistence;

import br.com.fiapx.auth.domain.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserJpaEntity {

	@Id
	private UUID id;

	@Column(nullable = false, length = 120)
	private String name;

	@Column(nullable = false, length = 180, unique = true)
	private String email;

	@Column(name = "password_hash", nullable = false, length = 100)
	private String passwordHash;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected UserJpaEntity() {}

	static UserJpaEntity fromDomain(User user) {
		UserJpaEntity entity = new UserJpaEntity();
		entity.id = user.id();
		entity.name = user.name();
		entity.email = user.email();
		entity.passwordHash = user.passwordHash();
		entity.createdAt = user.createdAt();
		return entity;
	}

	User toDomain() {
		return new User(id, name, email, passwordHash, createdAt);
	}
}
