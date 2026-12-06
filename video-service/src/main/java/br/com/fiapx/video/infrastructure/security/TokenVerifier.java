package br.com.fiapx.video.infrastructure.security;

import br.com.fiapx.video.application.port.AuthenticatedUser;
import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Valida localmente o JWT emitido pelo auth-service (mesmo segredo e emissor). */
@Component
public class TokenVerifier {

	private final JWTVerifier verifier;

	public TokenVerifier(JwtProperties properties) {
		this.verifier = JWT.require(Algorithm.HMAC256(properties.secret())).withIssuer(properties.issuer()).build();
	}

	public Optional<AuthenticatedUser> verify(String token) {
		try {
			DecodedJWT jwt = verifier.verify(token);
			return Optional.of(
				new AuthenticatedUser(
					UUID.fromString(jwt.getSubject()),
					jwt.getClaim("email").asString(),
					jwt.getClaim("name").asString()
				)
			);
		} catch (JWTVerificationException | IllegalArgumentException | NullPointerException e) {
			return Optional.empty();
		}
	}
}
