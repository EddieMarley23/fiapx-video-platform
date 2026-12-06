package br.com.fiapx.video.infrastructure.persistence;

import br.com.fiapx.video.domain.video.Video;
import br.com.fiapx.video.domain.video.VideoStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "videos")
public class VideoJpaEntity {

	@Id
	private UUID id;

	@Column(name = "owner_id", nullable = false)
	private UUID ownerId;

	@Column(name = "owner_email")
	private String ownerEmail;

	@Column(name = "original_filename", nullable = false)
	private String originalFilename;

	@Column(name = "size_bytes", nullable = false)
	private long sizeBytes;

	@Column(name = "storage_key", nullable = false)
	private String storageKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private VideoStatus status;

	@Column(name = "frame_count")
	private Integer frameCount;

	@Column(name = "frames_key")
	private String framesKey;

	@Column(name = "frames_size_bytes")
	private Long framesSizeBytes;

	@Column(name = "failure_reason", length = 1000)
	private String failureReason;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	/** Lock otimista: dois eventos concorrentes para o mesmo vídeo não se sobrescrevem. */
	@Version
	private long version;

	protected VideoJpaEntity() {}

	void copyFrom(Video video) {
		this.id = video.getId();
		this.ownerId = video.getOwnerId();
		this.ownerEmail = video.getOwnerEmail();
		this.originalFilename = video.getOriginalFilename();
		this.sizeBytes = video.getSizeBytes();
		this.storageKey = video.getStorageKey();
		this.status = video.getStatus();
		this.frameCount = video.getFrameCount();
		this.framesKey = video.getFramesKey();
		this.framesSizeBytes = video.getFramesSizeBytes();
		this.failureReason = truncate(video.getFailureReason());
		this.createdAt = video.getCreatedAt();
		this.updatedAt = video.getUpdatedAt();
	}

	static VideoJpaEntity newFrom(Video video) {
		VideoJpaEntity entity = new VideoJpaEntity();
		entity.copyFrom(video);
		return entity;
	}

	Video toDomain() {
		return new Video(
			id,
			ownerId,
			ownerEmail,
			originalFilename,
			sizeBytes,
			storageKey,
			status,
			frameCount,
			framesKey,
			framesSizeBytes,
			failureReason,
			createdAt,
			updatedAt
		);
	}

	private static String truncate(String value) {
		return value == null || value.length() <= 1000 ? value : value.substring(0, 1000);
	}
}
