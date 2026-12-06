package br.com.fiapx.video.infrastructure.messaging;

import br.com.fiapx.video.application.event.ProcessingStatusEvent;
import br.com.fiapx.video.application.usecase.UpdateProcessingStatusUseCase;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Consome o andamento do processamento. Uma falha é relançada: o container tenta de novo e, ao
 * esgotar as tentativas, a mensagem vai para a DLQ (nada é descartado em silêncio).
 */
@Component
public class ProcessingStatusListener {

	private final UpdateProcessingStatusUseCase updateStatus;
	private final ObjectMapper objectMapper;

	public ProcessingStatusListener(UpdateProcessingStatusUseCase updateStatus, ObjectMapper objectMapper) {
		this.updateStatus = updateStatus;
		this.objectMapper = objectMapper;
	}

	@RabbitListener(queues = RabbitTopology.STATUS_QUEUE)
	public void onStatus(Message message) {
		ProcessingStatusEvent event = objectMapper.readValue(
			new String(message.getBody(), StandardCharsets.UTF_8),
			ProcessingStatusEvent.class
		);
		updateStatus.apply(event);
	}
}
