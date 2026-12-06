package br.com.fiapx.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.auth.application.port.TokenIssuer;
import br.com.fiapx.auth.application.usecase.AuthenticateUserUseCase;
import br.com.fiapx.auth.application.usecase.RegisterUserUseCase;
import br.com.fiapx.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.fiapx.auth.domain.exception.InvalidCredentialsException;
import br.com.fiapx.auth.domain.user.User;
import br.com.fiapx.auth.infrastructure.security.BCryptPasswordHasher;
import br.com.fiapx.auth.infrastructure.security.JwtProperties;
import br.com.fiapx.auth.infrastructure.security.JwtTokenIssuer;
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthUseCasesTest {

	private static final String SECRET = "test-secret";

	private final Clock clock = Clock.fixed(Instant.now(), ZoneOffset.UTC);
	private InMemoryUserRepository repository;
	private RegisterUserUseCase register;
	private AuthenticateUserUseCase authenticate;

	@BeforeEach
	void setUp() {
		repository = new InMemoryUserRepository();
		BCryptPasswordHasher hasher = new BCryptPasswordHasher();
		register = new RegisterUserUseCase(repository, hasher, clock);
		authenticate = new AuthenticateUserUseCase(
			repository,
			hasher,
			new JwtTokenIssuer(new JwtProperties(SECRET, "fiapx-auth", 30), clock)
		);
	}

	@Test
	void registersUserWithHashedPassword() {
		User user = register.register("Ana", "Ana@Fiap.com", "s3nha-forte");

		assertThat(user.email()).isEqualTo("ana@fiap.com");
		assertThat(user.passwordHash()).isNotEqualTo("s3nha-forte").startsWith("$2");
		assertThat(repository.existsByEmail("ana@fiap.com")).isTrue();
	}

	@Test
	void rejectsDuplicatedEmailIgnoringCase() {
		register.register("Ana", "ana@fiap.com", "s3nha-forte");

		assertThatThrownBy(() -> register.register("Outra Ana", "ANA@fiap.com", "outra-senha"))
			.isInstanceOf(EmailAlreadyRegisteredException.class);
	}

	@Test
	void issuesVerifiableTokenForValidCredentials() {
		User user = register.register("Ana", "ana@fiap.com", "s3nha-forte");

		TokenIssuer.IssuedToken token = authenticate.authenticate("ana@fiap.com", "s3nha-forte");

		DecodedJWT jwt = JWT.require(Algorithm.HMAC256(SECRET)).withIssuer("fiapx-auth").build().verify(token.value());
		assertThat(jwt.getSubject()).isEqualTo(user.id().toString());
		assertThat(jwt.getClaim("email").asString()).isEqualTo("ana@fiap.com");
		assertThat(jwt.getClaim("name").asString()).isEqualTo("Ana");
		assertThat(token.expiresInSeconds()).isEqualTo(1800);
	}

	@Test
	void rejectsWrongPasswordAndUnknownEmailWithSameError() {
		register.register("Ana", "ana@fiap.com", "s3nha-forte");

		assertThatThrownBy(() -> authenticate.authenticate("ana@fiap.com", "errada"))
			.isInstanceOf(InvalidCredentialsException.class);
		assertThatThrownBy(() -> authenticate.authenticate("ninguem@fiap.com", "s3nha-forte"))
			.isInstanceOf(InvalidCredentialsException.class)
			.hasMessage("E-mail ou senha inválidos");
	}
}
