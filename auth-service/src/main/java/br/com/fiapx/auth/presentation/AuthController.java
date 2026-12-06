package br.com.fiapx.auth.presentation;

import br.com.fiapx.auth.application.port.TokenIssuer;
import br.com.fiapx.auth.application.usecase.AuthenticateUserUseCase;
import br.com.fiapx.auth.application.usecase.RegisterUserUseCase;
import br.com.fiapx.auth.presentation.dto.LoginRequest;
import br.com.fiapx.auth.presentation.dto.RegisterRequest;
import br.com.fiapx.auth.presentation.dto.TokenResponse;
import br.com.fiapx.auth.presentation.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticação")
public class AuthController {

	private final RegisterUserUseCase registerUser;
	private final AuthenticateUserUseCase authenticateUser;

	public AuthController(RegisterUserUseCase registerUser, AuthenticateUserUseCase authenticateUser) {
		this.registerUser = registerUser;
		this.authenticateUser = authenticateUser;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Cadastra um usuário")
	public UserResponse register(@Valid @RequestBody RegisterRequest request) {
		return UserResponse.from(registerUser.register(request.name(), request.email(), request.password()));
	}

	@PostMapping("/login")
	@Operation(summary = "Autentica com e-mail e senha e devolve um JWT")
	public TokenResponse login(@Valid @RequestBody LoginRequest request) {
		TokenIssuer.IssuedToken token = authenticateUser.authenticate(request.email(), request.password());
		return TokenResponse.bearer(token.value(), token.expiresInSeconds());
	}
}
