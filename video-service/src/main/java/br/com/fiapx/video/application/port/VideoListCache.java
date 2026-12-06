package br.com.fiapx.video.application.port;

import br.com.fiapx.video.application.usecase.VideoView;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cache da listagem de vídeos por usuário (consultada em polling pela interface). */
public interface VideoListCache {
	Optional<List<VideoView>> get(UUID ownerId);

	void put(UUID ownerId, List<VideoView> videos);

	void evict(UUID ownerId);
}
