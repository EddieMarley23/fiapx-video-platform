package br.com.fiapx.auth.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fiapx.auth.application.port.TokenIssuer;
import br.com.fiapx.auth.application.usecase.AuthenticateUserUseCase;
import br.com.fiapx.auth.application.usecase.RegisterUserUseCase;
import br.com.fiapx.auth.config.SecurityConfig;
import br.com.fiapx.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.fiapx.auth.domain.exception.InvalidCredentialsException;
import br.com.fiapx.auth.domain.user.User;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RegisterUserUseCase registerUser;

	@MockitoBean
	private AuthenticateUserUseCase authenticateUser;

	@Test
	void registerReturns201WithoutPassword() throws Exception {
		when(registerUser.register("Ana", "ana@fiap.com", "s3nha-forte"))
			.thenReturn(User.create("Ana", "ana@fiap.com", "$2a$hash", Instant.EPOCH));

		mockMvc
			.perform(
				post("/api/auth/register")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\":\"Ana\",\"email\":\"ana@fiap.com\",\"password\":\"s3nha-forte\"}")
			)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value("ana@fiap.com"))
			.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void registerValidatesPayload() throws Exception {
		mockMvc
			.perform(
				post("/api/auth/register")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\":\"\",\"email\":\"invalido\",\"password\":\"123\"}")
			)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").exists());
	}

	@Test
	void registerReturns409ForDuplicatedEmail() throws Exception {
		when(registerUser.register(anyString(), anyString(), anyString()))
			.thenThrow(new EmailAlreadyRegisteredException("ana@fiap.com"));

		mockMvc
			.perform(
				post("/api/auth/register")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\":\"Ana\",\"email\":\"ana@fiap.com\",\"password\":\"s3nha-forte\"}")
			)
			.andExpect(status().isConflict());
	}

	@Test
	void loginReturnsBearerToken() throws Exception {
		when(authenticateUser.authenticate("ana@fiap.com", "s3nha-forte"))
			.thenReturn(new TokenIssuer.IssuedToken("jwt-token", 3600));

		mockMvc
			.perform(
				post("/api/auth/login")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"email\":\"ana@fiap.com\",\"password\":\"s3nha-forte\"}")
			)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken").value("jwt-token"))
			.andExpect(jsonPath("$.tokenType").value("Bearer"))
			.andExpect(jsonPath("$.expiresIn").value(3600));
	}

	@Test
	void loginReturns401ForInvalidCredentials() throws Exception {
		when(authenticateUser.authenticate(any(), any())).thenThrow(new InvalidCredentialsException());

		mockMvc
			.perform(
				post("/api/auth/login")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"email\":\"ana@fiap.com\",\"password\":\"errada\"}")
			)
			.andExpect(status().isUnauthorized());
	}

	@Test
	void invalidEmailInDomainReturns400() throws Exception {
		when(authenticateUser.authenticate(any(), any())).thenThrow(new IllegalArgumentException("O e-mail é obrigatório"));

		mockMvc
			.perform(
				post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\" x\",\"password\":\"a\"}")
			)
			.andExpect(status().isBadRequest());
	}

	@Test
	void otherRoutesAreDenied() throws Exception {
		mockMvc.perform(get("/api/auth/users")).andExpect(status().isForbidden());
	}
}
