package br.com.fiapx.video.domain.exception;

import java.util.UUID;

/** Também usada quando o vídeo existe mas é de outro usuário: não revela a existência dele. */
public class VideoNotFoundException extends RuntimeException {

	public VideoNotFoundException(UUID id) {
		super("Vídeo " + id + " não encontrado");
	}
}
