package br.com.fiapx.auth.application.usecase;

import br.com.fiapx.auth.application.port.PasswordHasher;
import br.com.fiapx.auth.application.port.TokenIssuer;
import br.com.fiapx.auth.application.port.UserRepository;
import br.com.fiapx.auth.domain.exception.InvalidCredentialsException;
import br.com.fiapx.auth.domain.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticateUserUseCase {

	private final UserRepository userRepository;
	private final PasswordHasher passwordHasher;
	private final TokenIssuer tokenIssuer;

	public AuthenticateUserUseCase(
		UserRepository userRepository,
		PasswordHasher passwordHasher,
		TokenIssuer tokenIssuer
	) {
		this.userRepository = userRepository;
		this.passwordHasher = passwordHasher;
		this.tokenIssuer = tokenIssuer;
	}

	@Transactional(readOnly = true)
	public TokenIssuer.IssuedToken authenticate(String email, String rawPassword) {
		User user = userRepository
			.findByEmail(User.normalizeEmail(email))
			.filter(found -> passwordHasher.matches(rawPassword, found.passwordHash()))
			.orElseThrow(InvalidCredentialsException::new);
		return tokenIssuer.issue(user);
	}
}
