package br.com.fiapx.notification.application.event;

import java.time.Instant;
import java.util.UUID;

/** Contrato consumido de {@code video.processing.completed|failed} (publicado pelo processor-service). */
public record ProcessingStatusEvent(
	UUID eventId,
	UUID videoId,
	Status status,
	Integer frameCount,
	String framesKey,
	Long framesSizeBytes,
	String failureReason,
	String ownerEmail,
	String ownerName,
	String originalFilename,
	Instant occurredAt
) {
	public enum Status {
		PROCESSING,
		COMPLETED,
		FAILED,
	}
}
