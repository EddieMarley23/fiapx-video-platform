package br.com.fiapx.processor.infrastructure.messaging;

import br.com.fiapx.processor.application.event.VideoUploadedEvent;
import br.com.fiapx.processor.application.usecase.ProcessVideoUseCase;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Consome a fila de vídeos enviados. A concorrência por réplica é configurável
 * ({@code spring.rabbitmq.listener.simple.concurrency}) e o prefetch é 1: cada consumidor pega um
 * vídeo por vez, e os demais ficam na fila (durável) até haver capacidade — é isso que segura os
 * picos sem perder requisições. Para escalar, basta subir mais réplicas.
 */
@Component
public class VideoUploadedListener {

	private final ProcessVideoUseCase processVideo;
	private final ObjectMapper objectMapper;

	public VideoUploadedListener(ProcessVideoUseCase processVideo, ObjectMapper objectMapper) {
		this.processVideo = processVideo;
		this.objectMapper = objectMapper;
	}

	@RabbitListener(queues = RabbitTopology.PROCESSOR_QUEUE)
	public void onVideoUploaded(Message message) {
		processVideo.process(parse(message));
	}

	@RabbitListener(queues = RabbitTopology.PROCESSOR_QUEUE + ".dlq", concurrency = "1")
	public void onDeadLetter(Message message) {
		processVideo.failAfterRetries(parse(message));
	}

	private VideoUploadedEvent parse(Message message) {
		return objectMapper.readValue(new String(message.getBody(), StandardCharsets.UTF_8), VideoUploadedEvent.class);
	}
}
