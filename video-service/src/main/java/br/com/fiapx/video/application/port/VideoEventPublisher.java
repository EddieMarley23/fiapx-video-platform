package br.com.fiapx.video.application.port;

import br.com.fiapx.video.application.event.VideoUploadedEvent;

/**
 * Publica eventos de integração. A implementação grava no outbox, na mesma transação do vídeo:
 * o evento só existe se o vídeo foi salvo, e nunca se perde se o broker estiver fora.
 */
public interface VideoEventPublisher {
	void publish(VideoUploadedEvent event);
}
