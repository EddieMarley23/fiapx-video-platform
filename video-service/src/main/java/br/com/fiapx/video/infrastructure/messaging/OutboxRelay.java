package br.com.fiapx.video.infrastructure.messaging;

import br.com.fiapx.video.infrastructure.persistence.OutboxMessageJpaEntity;
import br.com.fiapx.video.infrastructure.persistence.OutboxMessageJpaRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publica no RabbitMQ as mensagens pendentes do outbox. A mensagem só é marcada como publicada
 * depois do "confirm" do broker; se o serviço cair no meio, ela é reenviada (at-least-once) e os
 * consumidores, idempotentes, absorvem a duplicata.
 */
@Component
public class OutboxRelay {

	private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

	private final OutboxMessageJpaRepository outboxRepository;
	private final RabbitTemplate rabbitTemplate;
	private final Clock clock;
	private final int batchSize;
	private final long confirmTimeoutMs;

	public OutboxRelay(
		OutboxMessageJpaRepository outboxRepository,
		RabbitTemplate rabbitTemplate,
		Clock clock,
		MeterRegistry meterRegistry,
		@Value("${app.outbox.batch-size:50}") int batchSize,
		@Value("${app.outbox.confirm-timeout-ms:5000}") long confirmTimeoutMs
	) {
		this.outboxRepository = outboxRepository;
		this.rabbitTemplate = rabbitTemplate;
		this.clock = clock;
		this.batchSize = batchSize;
		this.confirmTimeoutMs = confirmTimeoutMs;
		Gauge.builder("fiapx.outbox.pending", outboxRepository, OutboxMessageJpaRepository::countByPublishedAtIsNull)
			.description("Eventos gravados no outbox e ainda não publicados no broker")
			.register(meterRegistry);
	}

	@Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
	@Transactional
	public void relayPending() {
		List<OutboxMessageJpaEntity> batch = outboxRepository.lockPendingBatch(batchSize);
		if (batch.isEmpty()) {
			return;
		}

		try {
			rabbitTemplate.invoke(operations -> {
				for (OutboxMessageJpaEntity outbox : batch) {
					operations.send(outbox.getExchange(), outbox.getRoutingKey(), toAmqpMessage(outbox));
				}
				operations.waitForConfirmsOrDie(confirmTimeoutMs);
				return null;
			});
		} catch (AmqpException e) {
			log.warn("Broker indisponível; {} mensagem(ns) do outbox serão reenviadas: {}", batch.size(), e.getMessage());
			return;
		}

		Instant now = Instant.now(clock);
		batch.forEach(outbox -> outbox.markPublished(now));
		log.debug("{} mensagem(ns) do outbox publicadas", batch.size());
	}

	private static Message toAmqpMessage(OutboxMessageJpaEntity outbox) {
		return MessageBuilder.withBody(outbox.getPayload().getBytes(StandardCharsets.UTF_8))
			.setContentType(MessageProperties.CONTENT_TYPE_JSON)
			.setContentEncoding(StandardCharsets.UTF_8.name())
			.setMessageId(outbox.getId().toString())
			.setType(outbox.getMessageType())
			.setDeliveryMode(MessageDeliveryMode.PERSISTENT)
			.build();
	}
}
