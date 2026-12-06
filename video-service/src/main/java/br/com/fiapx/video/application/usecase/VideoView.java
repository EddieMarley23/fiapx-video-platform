package br.com.fiapx.video.application.usecase;

import br.com.fiapx.video.domain.video.Video;
import br.com.fiapx.video.domain.video.VideoStatus;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** Projeção de leitura do vídeo. Serializable porque é guardada no cache (Redis). */
public record VideoView(
	UUID id,
	String originalFilename,
	long sizeBytes,
	VideoStatus status,
	Integer frameCount,
	Long framesSizeBytes,
	String failureReason,
	Instant createdAt,
	Instant updatedAt
)
	implements Serializable {
	public static VideoView from(Video video) {
		return new VideoView(
			video.getId(),
			video.getOriginalFilename(),
			video.getSizeBytes(),
			video.getStatus(),
			video.getFrameCount(),
			video.getFramesSizeBytes(),
			video.getFailureReason(),
			video.getCreatedAt(),
			video.getUpdatedAt()
		);
	}
}
