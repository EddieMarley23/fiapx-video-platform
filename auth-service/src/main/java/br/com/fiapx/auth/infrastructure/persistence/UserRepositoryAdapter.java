package br.com.fiapx.auth.infrastructure.persistence;

import br.com.fiapx.auth.application.port.UserRepository;
import br.com.fiapx.auth.domain.user.User;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class UserRepositoryAdapter implements UserRepository {

	private final UserJpaRepository jpaRepository;

	UserRepositoryAdapter(UserJpaRepository jpaRepository) {
		this.jpaRepository = jpaRepository;
	}

	@Override
	public User save(User user) {
		return jpaRepository.save(UserJpaEntity.fromDomain(user)).toDomain();
	}

	@Override
	public Optional<User> findByEmail(String email) {
		return jpaRepository.findByEmail(email).map(UserJpaEntity::toDomain);
	}

	@Override
	public boolean existsByEmail(String email) {
		return jpaRepository.existsByEmail(email);
	}
}
