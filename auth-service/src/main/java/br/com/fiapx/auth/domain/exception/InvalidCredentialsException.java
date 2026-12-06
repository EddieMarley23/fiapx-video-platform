package br.com.fiapx.auth.domain.exception;

/** Mensagem única para e-mail inexistente e senha errada: não revela quais e-mails existem. */
public class InvalidCredentialsException extends RuntimeException {

	public InvalidCredentialsException() {
		super("E-mail ou senha inválidos");
	}
}
