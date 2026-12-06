package br.com.fiapx.video.presentation.dto;

import br.com.fiapx.video.application.usecase.VideoView;
import br.com.fiapx.video.domain.video.VideoStatus;
import java.time.Instant;
import java.util.UUID;

public record VideoResponse(
	UUID id,
	String filename,
	long sizeBytes,
	VideoStatus status,
	Integer frameCount,
	Long zipSizeBytes,
	String failureReason,
	String downloadUrl,
	Instant createdAt,
	Instant updatedAt
) {
	public static VideoResponse from(VideoView view) {
		String downloadUrl = view.status() == VideoStatus.COMPLETED ? "/api/videos/" + view.id() + "/download" : null;
		return new VideoResponse(
			view.id(),
			view.originalFilename(),
			view.sizeBytes(),
			view.status(),
			view.frameCount(),
			view.framesSizeBytes(),
			view.failureReason(),
			downloadUrl,
			view.createdAt(),
			view.updatedAt()
		);
	}
}
