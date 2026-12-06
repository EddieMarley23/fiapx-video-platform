package br.com.fiapx.notification.infrastructure.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologia do RabbitMQ. Os três serviços que usam o broker declaram a topologia inteira com os
 * mesmos argumentos (declarações são idempotentes): não importa quem sobe primeiro, nenhuma
 * mensagem é descartada por falta da fila de destino.
 *
 * <pre>
 * fiapx.video.events (topic)
 *   video.uploaded              ──▶ processor.video-uploaded        ──▶ processor-service
 *   video.processing.*          ──▶ video.processing-status         ──▶ video-service
 *   video.processing.completed  ──▶ notification.processing-results ──▶ notification-service
 *   video.processing.failed     ──▶ notification.processing-results
 * fiapx.dlx (direct) ──▶ uma fila ".dlq" para cada fila acima
 * </pre>
 */
@Configuration
public class RabbitTopology {

	public static final String EVENTS_EXCHANGE = "fiapx.video.events";
	public static final String DEAD_LETTER_EXCHANGE = "fiapx.dlx";

	public static final String VIDEO_UPLOADED = "video.uploaded";
	public static final String PROCESSING_STARTED = "video.processing.started";
	public static final String PROCESSING_COMPLETED = "video.processing.completed";
	public static final String PROCESSING_FAILED = "video.processing.failed";

	public static final String PROCESSOR_QUEUE = "processor.video-uploaded";
	public static final String STATUS_QUEUE = "video.processing-status";
	public static final String NOTIFICATION_QUEUE = "notification.processing-results";

	private static final String DLQ_SUFFIX = ".dlq";

	@Bean
	public Declarables fiapxTopology() {
		TopicExchange events = new TopicExchange(EVENTS_EXCHANGE, true, false);
		DirectExchange deadLetters = new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);

		Queue processor = queue(PROCESSOR_QUEUE);
		Queue status = queue(STATUS_QUEUE);
		Queue notification = queue(NOTIFICATION_QUEUE);
		Queue processorDlq = QueueBuilder.durable(PROCESSOR_QUEUE + DLQ_SUFFIX).build();
		Queue statusDlq = QueueBuilder.durable(STATUS_QUEUE + DLQ_SUFFIX).build();
		Queue notificationDlq = QueueBuilder.durable(NOTIFICATION_QUEUE + DLQ_SUFFIX).build();

		return new Declarables(
			events,
			deadLetters,
			processor,
			status,
			notification,
			processorDlq,
			statusDlq,
			notificationDlq,
			BindingBuilder.bind(processor).to(events).with(VIDEO_UPLOADED),
			BindingBuilder.bind(status).to(events).with("video.processing.*"),
			BindingBuilder.bind(notification).to(events).with(PROCESSING_COMPLETED),
			BindingBuilder.bind(notification).to(events).with(PROCESSING_FAILED),
			deadLetterBinding(processorDlq, deadLetters),
			deadLetterBinding(statusDlq, deadLetters),
			deadLetterBinding(notificationDlq, deadLetters)
		);
	}

	private static Queue queue(String name) {
		return QueueBuilder.durable(name)
			.deadLetterExchange(DEAD_LETTER_EXCHANGE)
			.deadLetterRoutingKey(name + DLQ_SUFFIX)
			.build();
	}

	private static Binding deadLetterBinding(Queue dlq, DirectExchange deadLetters) {
		return BindingBuilder.bind(dlq).to(deadLetters).with(dlq.getName());
	}
}
