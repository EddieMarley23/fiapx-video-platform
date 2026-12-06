package br.com.fiapx.auth.infrastructure.security;

import br.com.fiapx.auth.application.port.TokenIssuer;
import br.com.fiapx.auth.domain.user.User;
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * Emite um JWT HS256. Os demais serviços validam o token com o mesmo segredo e emissor, sem
 * chamar o auth-service (autenticação stateless, sem ponto único de falha em cada requisição).
 *
 * <p>Claims: {@code sub} = id do usuário, {@code email} e {@code name}.
 */
@Component
public class JwtTokenIssuer implements TokenIssuer {

	private final JwtProperties properties;
	private final Clock clock;

	public JwtTokenIssuer(JwtProperties properties, Clock clock) {
		this.properties = properties;
		this.clock = clock;
	}

	@Override
	public IssuedToken issue(User user) {
		Instant now = Instant.now(clock);
		Duration ttl = Duration.ofMinutes(properties.expirationMinutes());
		String token = JWT.create()
			.withIssuer(properties.issuer())
			.withSubject(user.id().toString())
			.withClaim("email", user.email())
			.withClaim("name", user.name())
			.withIssuedAt(now)
			.withExpiresAt(now.plus(ttl))
			.sign(Algorithm.HMAC256(properties.secret()));
		return new IssuedToken(token, ttl.toSeconds());
	}
}
