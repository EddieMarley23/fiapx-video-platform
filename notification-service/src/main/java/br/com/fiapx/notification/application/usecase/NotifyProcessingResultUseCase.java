package br.com.fiapx.notification.application.usecase;

import br.com.fiapx.notification.application.event.ProcessingStatusEvent;
import br.com.fiapx.notification.application.event.ProcessingStatusEvent.Status;
import br.com.fiapx.notification.application.port.EmailSender;
import br.com.fiapx.notification.application.port.EmailSender.EmailMessage;
import br.com.fiapx.notification.application.port.ProcessedEventStore;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Avisa o usuário por e-mail quando o processamento falha (e, se habilitado, quando conclui).
 *
 * <p>Entrega "pelo menos uma vez": o evento só é marcado como processado depois do envio. Se o
 * SMTP falhar, a exceção sobe e o broker tenta de novo; se o e-mail sair mas a marcação falhar,
 * no pior caso o usuário recebe o aviso duas vezes — nunca fica sem ele.
 */
@Service
public class NotifyProcessingResultUseCase {

	private static final Logger log = LoggerFactory.getLogger(NotifyProcessingResultUseCase.class);

	private final EmailSender emailSender;
	private final ProcessedEventStore processedEvents;
	private final NotificationProperties properties;
	private final MeterRegistry meterRegistry;

	public NotifyProcessingResultUseCase(
		EmailSender emailSender,
		ProcessedEventStore processedEvents,
		NotificationProperties properties,
		MeterRegistry meterRegistry
	) {
		this.emailSender = emailSender;
		this.processedEvents = processedEvents;
		this.properties = properties;
		this.meterRegistry = meterRegistry;
	}

	/** @return true se um e-mail foi enviado */
	public boolean handle(ProcessingStatusEvent event) {
		if (!shouldNotify(event)) {
			return false;
		}
		if (processedEvents.alreadyProcessed(event.eventId())) {
			log.info("Evento {} já notificado; ignorando a duplicata", event.eventId());
			return false;
		}

		emailSender.send(event.status() == Status.FAILED ? failureEmail(event) : successEmail(event));
		processedEvents.markProcessed(event.eventId());
		meterRegistry.counter("fiapx.notifications.sent", "type", event.status().name()).increment();
		log.info("Notificação de {} enviada para o vídeo {}", event.status(), event.videoId());
		return true;
	}

	private boolean shouldNotify(ProcessingStatusEvent event) {
		if (event.ownerEmail() == null || event.ownerEmail().isBlank()) {
			log.warn("Evento {} sem e-mail do usuário; nada a notificar", event.eventId());
			return false;
		}
		return event.status() == Status.FAILED || (event.status() == Status.COMPLETED && properties.notifyOnSuccess());
	}

	private EmailMessage failureEmail(ProcessingStatusEvent event) {
		String body =
			"""
			Olá, %s!

			Não conseguimos processar o vídeo "%s".

			Motivo: %s

			Verifique se o arquivo está íntegro e envie-o novamente em %s.

			Equipe FIAP X
			""".formatted(greeting(event), event.originalFilename(), event.failureReason(), properties.publicUrl());
		return new EmailMessage(event.ownerEmail(), "[FIAP X] Falha no processamento de " + event.originalFilename(), body);
	}

	private EmailMessage successEmail(ProcessingStatusEvent event) {
		String body =
			"""
			Olá, %s!

			O vídeo "%s" foi processado: %d frames extraídos.

			O arquivo .zip já está disponível para download em %s.

			Equipe FIAP X
			""".formatted(
				greeting(event),
				event.originalFilename(),
				event.frameCount() == null ? 0 : event.frameCount(),
				properties.publicUrl()
			);
		return new EmailMessage(event.ownerEmail(), "[FIAP X] Seu vídeo " + event.originalFilename() + " está pronto", body);
	}

	private static String greeting(ProcessingStatusEvent event) {
		return event.ownerName() == null || event.ownerName().isBlank() ? event.ownerEmail() : event.ownerName();
	}
}
