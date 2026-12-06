package br.com.fiapx.processor.application.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Contrato publicado em {@code video.processing.started|completed|failed}. Consumido pelo
 * video-service (status) e pelo notification-service (e-mail ao usuário).
 */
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
		PROCESSING("video.processing.started"),
		COMPLETED("video.processing.completed"),
		FAILED("video.processing.failed");

		private final String routingKey;

		Status(String routingKey) {
			this.routingKey = routingKey;
		}

		public String routingKey() {
			return routingKey;
		}
	}
}
