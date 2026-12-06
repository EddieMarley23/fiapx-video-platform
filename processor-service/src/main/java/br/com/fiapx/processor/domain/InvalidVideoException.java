package br.com.fiapx.processor.domain;

/**
 * O vídeo em si não pode ser processado (corrompido, sem frames, longo demais). Não adianta tentar
 * de novo: o vídeo é marcado como FAILED na hora e o usuário é notificado.
 */
public class InvalidVideoException extends RuntimeException {

	public InvalidVideoException(String message) {
		super(message);
	}
}
