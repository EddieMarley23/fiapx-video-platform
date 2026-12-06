package br.com.fiapx.video.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxMessageJpaRepository extends JpaRepository<OutboxMessageJpaEntity, UUID> {
	/**
	 * Trava um lote de mensagens pendentes. {@code SKIP LOCKED} deixa várias réplicas do serviço
	 * rodarem o relay ao mesmo tempo sem publicar a mesma mensagem duas vezes.
	 */
	@Query(
		value = """
		SELECT * FROM outbox_messages
		WHERE published_at IS NULL
		ORDER BY created_at
		LIMIT :limit
		FOR UPDATE SKIP LOCKED
		""",
		nativeQuery = true
	)
	List<OutboxMessageJpaEntity> lockPendingBatch(@Param("limit") int limit);

	long countByPublishedAtIsNull();
}
