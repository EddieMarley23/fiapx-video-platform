package br.com.fiapx.notification.infrastructure.messaging;

import br.com.fiapx.notification.application.event.ProcessingStatusEvent;
import br.com.fiapx.notification.application.usecase.NotifyProcessingResultUseCase;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Falhas (SMTP/Redis fora) são relançadas: retry e, esgotado, DLQ — o aviso não se perde. */
@Component
public class ProcessingResultListener {

	private final NotifyProcessingResultUseCase notify;
	private final ObjectMapper objectMapper;

	public ProcessingResultListener(NotifyProcessingResultUseCase notify, ObjectMapper objectMapper) {
		this.notify = notify;
		this.objectMapper = objectMapper;
	}

	@RabbitListener(queues = RabbitTopology.NOTIFICATION_QUEUE)
	public void onResult(Message message) {
		notify.handle(
			objectMapper.readValue(new String(message.getBody(), StandardCharsets.UTF_8), ProcessingStatusEvent.class)
		);
	}
}
