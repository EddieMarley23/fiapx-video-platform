package br.com.fiapx.video.application.usecase;

import br.com.fiapx.video.application.port.VideoListCache;
import br.com.fiapx.video.application.port.VideoRepository;
import br.com.fiapx.video.application.port.VideoStorage;
import br.com.fiapx.video.domain.exception.VideoNotFoundException;
import br.com.fiapx.video.domain.exception.VideoNotReadyException;
import br.com.fiapx.video.domain.video.Video;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Consultas do usuário: listagem de status (com cache), detalhe e download do .zip. */
@Service
public class VideoQueryUseCase {

	private final VideoRepository repository;
	private final VideoStorage storage;
	private final VideoListCache listCache;

	public VideoQueryUseCase(VideoRepository repository, VideoStorage storage, VideoListCache listCache) {
		this.repository = repository;
		this.storage = storage;
		this.listCache = listCache;
	}

	public List<VideoView> listByOwner(UUID ownerId) {
		return listCache
			.get(ownerId)
			.orElseGet(() -> {
				List<VideoView> videos = repository.findAllByOwner(ownerId).stream().map(VideoView::from).toList();
				listCache.put(ownerId, videos);
				return videos;
			});
	}

	public VideoView get(UUID ownerId, UUID videoId) {
		return VideoView.from(findOwned(ownerId, videoId));
	}

	public FramesDownload downloadFrames(UUID ownerId, UUID videoId) {
		Video video = findOwned(ownerId, videoId);
		if (!video.isDownloadable()) {
			throw new VideoNotReadyException(videoId, video.getStatus());
		}
		return new FramesDownload(video.framesFilename(), video.getFramesSizeBytes(), storage.open(video.getFramesKey()));
	}

	private Video findOwned(UUID ownerId, UUID videoId) {
		return repository
			.findById(videoId)
			.filter(video -> video.getOwnerId().equals(ownerId))
			.orElseThrow(() -> new VideoNotFoundException(videoId));
	}

	public record FramesDownload(String filename, Long sizeBytes, InputStream content) {}
}
