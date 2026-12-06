package br.com.fiapx.video.application.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Contrato publicado pelo processor-service em {@code video.processing.started|completed|failed}.
 * Campos não usados por este serviço são ignorados na desserialização.
 */
public record ProcessingStatusEvent(
	UUID eventId,
	UUID videoId,
	Status status,
	Integer frameCount,
	String framesKey,
	Long framesSizeBytes,
	String failureReason,
	Instant occurredAt
) {
	public enum Status {
		PROCESSING,
		COMPLETED,
		FAILED,
	}
}
