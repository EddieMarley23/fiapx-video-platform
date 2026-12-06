package br.com.fiapx.video.domain.exception;

public class InvalidUploadException extends RuntimeException {

	public InvalidUploadException(String message) {
		super(message);
	}
}
