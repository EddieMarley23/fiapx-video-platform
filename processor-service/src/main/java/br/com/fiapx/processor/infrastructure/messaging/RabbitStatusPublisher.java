package br.com.fiapx.processor.infrastructure.messaging;

import br.com.fiapx.processor.application.event.ProcessingStatusEvent;
import br.com.fiapx.processor.application.port.StatusPublisher;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Publica o andamento e espera o "confirm" do broker. Só depois disso a mensagem de entrada é
 * confirmada (ack): se o broker não recebeu o resultado, o vídeo é processado de novo.
 */
@Component
public class RabbitStatusPublisher implements StatusPublisher {

	private final RabbitTemplate rabbitTemplate;
	private final ObjectMapper objectMapper;
	private final long confirmTimeoutMs;

	public RabbitStatusPublisher(
		RabbitTemplate rabbitTemplate,
		ObjectMapper objectMapper,
		@Value("${app.messaging.confirm-timeout-ms:5000}") long confirmTimeoutMs
	) {
		this.rabbitTemplate = rabbitTemplate;
		this.objectMapper = objectMapper;
		this.confirmTimeoutMs = confirmTimeoutMs;
	}

	@Override
	public void publish(ProcessingStatusEvent event) {
		Message message = MessageBuilder.withBody(objectMapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8))
			.setContentType(MessageProperties.CONTENT_TYPE_JSON)
			.setContentEncoding(StandardCharsets.UTF_8.name())
			.setMessageId(event.eventId().toString())
			.setType(event.status().name())
			.setDeliveryMode(MessageDeliveryMode.PERSISTENT)
			.build();
		rabbitTemplate.invoke(operations -> {
			operations.send(RabbitTopology.EVENTS_EXCHANGE, event.status().routingKey(), message);
			operations.waitForConfirmsOrDie(confirmTimeoutMs);
			return null;
		});
	}
}
