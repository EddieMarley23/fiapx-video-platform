package br.com.fiapx.auth.application;

import br.com.fiapx.auth.application.port.UserRepository;
import br.com.fiapx.auth.domain.user.User;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Dublê de teste do repositório, compartilhado pelos testes unitários e pelos cenários BDD. */
public class InMemoryUserRepository implements UserRepository {

	private final Map<String, User> byEmail = new HashMap<>();

	@Override
	public User save(User user) {
		byEmail.put(user.email(), user);
		return user;
	}

	@Override
	public Optional<User> findByEmail(String email) {
		return Optional.ofNullable(byEmail.get(email));
	}

	@Override
	public boolean existsByEmail(String email) {
		return byEmail.containsKey(email);
	}
}
