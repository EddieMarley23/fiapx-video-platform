package br.com.fiapx.video.presentation.handler;

import br.com.fiapx.video.domain.exception.InvalidUploadException;
import br.com.fiapx.video.domain.exception.UnsupportedVideoFormatException;
import br.com.fiapx.video.domain.exception.VideoNotFoundException;
import br.com.fiapx.video.domain.exception.VideoNotReadyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler({ UnsupportedVideoFormatException.class, InvalidUploadException.class })
	public ProblemDetail handleBadUpload(RuntimeException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
	}

	@ExceptionHandler(MissingServletRequestPartException.class)
	public ProblemDetail handleMissingPart(MissingServletRequestPartException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Envie ao menos um vídeo no campo 'files'");
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ProblemDetail handleTooLarge(MaxUploadSizeExceededException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE, "Arquivo maior que o limite permitido");
	}

	@ExceptionHandler(VideoNotFoundException.class)
	public ProblemDetail handleNotFound(VideoNotFoundException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
	}

	@ExceptionHandler(VideoNotReadyException.class)
	public ProblemDetail handleNotReady(VideoNotReadyException e) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
	}

	@ExceptionHandler(RuntimeException.class)
	public ProblemDetail handleUnexpected(RuntimeException e) {
		log.error("Erro inesperado", e);
		return ProblemDetail.forStatusAndDetail(
			HttpStatus.SERVICE_UNAVAILABLE,
			"Não foi possível concluir a operação agora. Tente novamente em instantes."
		);
	}
}
