package br.com.fiapx.processor.application.event;

import java.time.Instant;
import java.util.UUID;

/** Contrato consumido de {@code video.uploaded} (publicado pelo video-service). */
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
