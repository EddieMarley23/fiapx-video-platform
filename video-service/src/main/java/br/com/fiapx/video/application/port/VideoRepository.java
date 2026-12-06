package br.com.fiapx.video.application.port;

import br.com.fiapx.video.domain.video.Video;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VideoRepository {
	Video save(Video video);

	Optional<Video> findById(UUID id);

	/** Vídeos do usuário, do mais recente para o mais antigo. */
	List<Video> findAllByOwner(UUID ownerId);
}
