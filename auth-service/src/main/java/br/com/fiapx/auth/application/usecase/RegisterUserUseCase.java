package br.com.fiapx.auth.application.usecase;

import br.com.fiapx.auth.application.port.PasswordHasher;
import br.com.fiapx.auth.application.port.UserRepository;
import br.com.fiapx.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.fiapx.auth.domain.user.User;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegisterUserUseCase {

	private final UserRepository userRepository;
	private final PasswordHasher passwordHasher;
	private final Clock clock;

	public RegisterUserUseCase(UserRepository userRepository, PasswordHasher passwordHasher, Clock clock) {
		this.userRepository = userRepository;
		this.passwordHasher = passwordHasher;
		this.clock = clock;
	}

	@Transactional
	public User register(String name, String email, String rawPassword) {
		String normalizedEmail = User.normalizeEmail(email);
		if (userRepository.existsByEmail(normalizedEmail)) {
			throw new EmailAlreadyRegisteredException(normalizedEmail);
		}
		User user = User.create(name, normalizedEmail, passwordHasher.hash(rawPassword), Instant.now(clock));
		return userRepository.save(user);
	}
}
