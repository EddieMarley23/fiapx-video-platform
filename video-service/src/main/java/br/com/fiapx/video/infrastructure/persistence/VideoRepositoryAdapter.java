package br.com.fiapx.video.infrastructure.persistence;

import br.com.fiapx.video.application.port.VideoRepository;
import br.com.fiapx.video.domain.video.Video;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class VideoRepositoryAdapter implements VideoRepository {

	private final VideoJpaRepository jpaRepository;

	VideoRepositoryAdapter(VideoJpaRepository jpaRepository) {
		this.jpaRepository = jpaRepository;
	}

	@Override
	@Transactional
	public Video save(Video video) {
		VideoJpaEntity entity = jpaRepository
			.findById(video.getId())
			.map(existing -> {
				existing.copyFrom(video);
				return existing;
			})
			.orElseGet(() -> VideoJpaEntity.newFrom(video));
		return jpaRepository.save(entity).toDomain();
	}

	@Override
	public Optional<Video> findById(UUID id) {
		return jpaRepository.findById(id).map(VideoJpaEntity::toDomain);
	}

	@Override
	public List<Video> findAllByOwner(UUID ownerId) {
		return jpaRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(VideoJpaEntity::toDomain).toList();
	}
}
