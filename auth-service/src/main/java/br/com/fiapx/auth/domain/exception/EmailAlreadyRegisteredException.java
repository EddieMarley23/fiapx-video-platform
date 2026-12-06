package br.com.fiapx.auth.domain.exception;

public class EmailAlreadyRegisteredException extends RuntimeException {

	public EmailAlreadyRegisteredException(String email) {
		super("Já existe um usuário cadastrado com o e-mail " + email);
	}
}
