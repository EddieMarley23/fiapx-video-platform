package br.com.fiapx.auth.application.port;

import br.com.fiapx.auth.domain.user.User;

public interface TokenIssuer {
	IssuedToken issue(User user);

	record IssuedToken(String value, long expiresInSeconds) {}
}
