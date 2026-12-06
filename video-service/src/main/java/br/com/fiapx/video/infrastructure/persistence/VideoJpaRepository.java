package br.com.fiapx.video.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface VideoJpaRepository extends JpaRepository<VideoJpaEntity, UUID> {
	List<VideoJpaEntity> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);
}
