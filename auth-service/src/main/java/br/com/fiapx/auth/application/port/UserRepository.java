package br.com.fiapx.auth.application.port;

import br.com.fiapx.auth.domain.user.User;
import java.util.Optional;

public interface UserRepository {
	User save(User user);

	Optional<User> findByEmail(String email);

	boolean existsByEmail(String email);
}
