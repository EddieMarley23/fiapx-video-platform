package br.com.fiapx.video.domain.exception;

import br.com.fiapx.video.domain.video.VideoStatus;
import java.util.UUID;

public class VideoNotReadyException extends RuntimeException {

	public VideoNotReadyException(UUID id, VideoStatus status) {
		super("O vídeo " + id + " ainda não pode ser baixado (status atual: " + status + ")");
	}
}
