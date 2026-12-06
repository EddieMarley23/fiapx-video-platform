package br.com.fiapx.video.domain.video;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Agregado Vídeo. As transições de status são idempotentes e só avançam: um evento repetido ou
 * fora de ordem (por exemplo "PROCESSING" chegando depois de "COMPLETED") é ignorado, o que torna
 * o consumidor de eventos seguro contra reentregas do broker.
 */
public class Video {

	private final UUID id;
	private final UUID ownerId;
	private final String ownerEmail;
	private final String originalFilename;
	private final long sizeBytes;
	private final String storageKey;
	private final Instant createdAt;
	private VideoStatus status;
	private Integer frameCount;
	private String framesKey;
	private Long framesSizeBytes;
	private String failureReason;
	private Instant updatedAt;

	@SuppressWarnings("java:S107") // reconstrução completa a partir da persistência
	public Video(
		UUID id,
		UUID ownerId,
		String ownerEmail,
		String originalFilename,
		long sizeBytes,
		String storageKey,
		VideoStatus status,
		Integer frameCount,
		String framesKey,
		Long framesSizeBytes,
		String failureReason,
		Instant createdAt,
		Instant updatedAt
	) {
		this.id = Objects.requireNonNull(id);
		this.ownerId = Objects.requireNonNull(ownerId);
		this.ownerEmail = ownerEmail;
		this.originalFilename = Objects.requireNonNull(originalFilename);
		this.sizeBytes = sizeBytes;
		this.storageKey = Objects.requireNonNull(storageKey);
		this.status = Objects.requireNonNull(status);
		this.frameCount = frameCount;
		this.framesKey = framesKey;
		this.framesSizeBytes = framesSizeBytes;
		this.failureReason = failureReason;
		this.createdAt = Objects.requireNonNull(createdAt);
		this.updatedAt = Objects.requireNonNull(updatedAt);
	}

	/** Novo vídeo recebido, aguardando processamento. */
	public static Video register(
		UUID id,
		UUID ownerId,
		String ownerEmail,
		String originalFilename,
		long sizeBytes,
		String storageKey,
		Instant now
	) {
		return new Video(
			id,
			ownerId,
			ownerEmail,
			originalFilename,
			sizeBytes,
			storageKey,
			VideoStatus.PENDING,
			null,
			null,
			null,
			null,
			now,
			now
		);
	}

	/** @return true se o status mudou */
	public boolean startProcessing(Instant now) {
		if (status != VideoStatus.PENDING) {
			return false;
		}
		status = VideoStatus.PROCESSING;
		updatedAt = now;
		return true;
	}

	/** @return true se o status mudou */
	public boolean complete(int frameCount, String framesKey, long framesSizeBytes, Instant now) {
		if (status.isFinal()) {
			return false;
		}
		this.status = VideoStatus.COMPLETED;
		this.frameCount = frameCount;
		this.framesKey = Objects.requireNonNull(framesKey);
		this.framesSizeBytes = framesSizeBytes;
		this.updatedAt = now;
		return true;
	}

	/** @return true se o status mudou */
	public boolean fail(String reason, Instant now) {
		if (status.isFinal()) {
			return false;
		}
		this.status = VideoStatus.FAILED;
		this.failureReason = reason;
		this.updatedAt = now;
		return true;
	}

	public boolean isDownloadable() {
		return status == VideoStatus.COMPLETED && framesKey != null;
	}

	/** Nome sugerido para o .zip: "aula.mp4" vira "aula_frames.zip". */
	public String framesFilename() {
		int dot = originalFilename.lastIndexOf('.');
		String base = dot > 0 ? originalFilename.substring(0, dot) : originalFilename;
		return base + "_frames.zip";
	}

	public UUID getId() {
		return id;
	}

	public UUID getOwnerId() {
		return ownerId;
	}

	public String getOwnerEmail() {
		return ownerEmail;
	}

	public String getOriginalFilename() {
		return originalFilename;
	}

	public long getSizeBytes() {
		return sizeBytes;
	}

	public String getStorageKey() {
		return storageKey;
	}

	public VideoStatus getStatus() {
		return status;
	}

	public Integer getFrameCount() {
		return frameCount;
	}

	public String getFramesKey() {
		return framesKey;
	}

	public Long getFramesSizeBytes() {
		return framesSizeBytes;
	}

	public String getFailureReason() {
		return failureReason;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
