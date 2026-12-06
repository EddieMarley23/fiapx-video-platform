package br.com.fiapx.video.infrastructure.messaging;

import br.com.fiapx.video.application.event.VideoUploadedEvent;
import br.com.fiapx.video.application.port.VideoEventPublisher;
import br.com.fiapx.video.infrastructure.persistence.OutboxMessageJpaEntity;
import br.com.fiapx.video.infrastructure.persistence.OutboxMessageJpaRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Component
public class OutboxVideoEventPublisher implements VideoEventPublisher {

	private final OutboxMessageJpaRepository outboxRepository;
	private final ObjectMapper objectMapper;
	private final Clock clock;

	public OutboxVideoEventPublisher(OutboxMessageJpaRepository outboxRepository, ObjectMapper objectMapper, Clock clock) {
		this.outboxRepository = outboxRepository;
		this.objectMapper = objectMapper;
		this.clock = clock;
	}

	/** Exige uma transação aberta: o evento é gravado junto com o vídeo, ou não é gravado. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void publish(VideoUploadedEvent event) {
		outboxRepository.save(
			new OutboxMessageJpaEntity(
				event.eventId(),
				RabbitTopology.EVENTS_EXCHANGE,
				RabbitTopology.VIDEO_UPLOADED,
				"VideoUploaded",
				objectMapper.writeValueAsString(event),
				Instant.now(clock)
			)
		);
	}
}
