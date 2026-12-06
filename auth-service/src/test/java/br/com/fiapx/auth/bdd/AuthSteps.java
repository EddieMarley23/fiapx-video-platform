package br.com.fiapx.auth.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fiapx.auth.application.InMemoryUserRepository;
import br.com.fiapx.auth.application.port.TokenIssuer;
import br.com.fiapx.auth.application.usecase.AuthenticateUserUseCase;
import br.com.fiapx.auth.application.usecase.RegisterUserUseCase;
import br.com.fiapx.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.fiapx.auth.domain.exception.InvalidCredentialsException;
import br.com.fiapx.auth.infrastructure.security.BCryptPasswordHasher;
import br.com.fiapx.auth.infrastructure.security.JwtProperties;
import br.com.fiapx.auth.infrastructure.security.JwtTokenIssuer;
import com.auth0.jwt.JWT;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import java.time.Clock;

public class AuthSteps {

	private final InMemoryUserRepository repository = new InMemoryUserRepository();
	private final BCryptPasswordHasher hasher = new BCryptPasswordHasher();
	private final RegisterUserUseCase register = new RegisterUserUseCase(repository, hasher, Clock.systemUTC());
	private final AuthenticateUserUseCase authenticate = new AuthenticateUserUseCase(
		repository,
		hasher,
		new JwtTokenIssuer(new JwtProperties("bdd-secret", "fiapx-auth", 60), Clock.systemUTC())
	);

	private TokenIssuer.IssuedToken token;
	private RuntimeException error;

	@Dado("que não existe usuário com o e-mail {string}")
	public void noUser(String email) {
		assertThat(repository.existsByEmail(email)).isFalse();
	}

	@Dado("que já existe um usuário com o e-mail {string}")
	public void existingUser(String email) {
		register.register("Existente", email, "senha-segura");
	}

	@Quando("eu me cadastro com nome {string}, e-mail {string} e senha {string}")
	public void registerUser(String name, String email, String password) {
		try {
			register.register(name, email, password);
		} catch (RuntimeException e) {
			error = e;
		}
	}

	@Quando("faço login com e-mail {string} e senha {string}")
	public void login(String email, String password) {
		try {
			token = authenticate.authenticate(email, password);
		} catch (RuntimeException e) {
			error = e;
		}
	}

	@Então("recebo um token de acesso que identifica o e-mail {string}")
	public void receivesToken(String email) {
		assertThat(error).isNull();
		assertThat(JWT.decode(token.value()).getClaim("email").asString()).isEqualTo(email);
	}

	@Então("o cadastro é recusado por e-mail duplicado")
	public void duplicatedEmail() {
		assertThat(error).isInstanceOf(EmailAlreadyRegisteredException.class);
	}

	@Então("o login é recusado")
	public void loginRefused() {
		assertThat(error).isInstanceOf(InvalidCredentialsException.class);
		assertThat(token).isNull();
	}
}
