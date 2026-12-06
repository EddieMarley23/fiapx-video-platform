package br.com.fiapx.video.application.event;

import java.time.Instant;
import java.util.UUID;

/** Contrato publicado em {@code video.uploaded}. Consumido pelo processor-service. */
public record VideoUploadedEvent(
	UUID eventId,
	UUID videoId,
	UUID ownerId,
	String ownerEmail,
	String ownerName,
	String originalFilename,
	String storageKey,
	Instant occurredAt
) {}
