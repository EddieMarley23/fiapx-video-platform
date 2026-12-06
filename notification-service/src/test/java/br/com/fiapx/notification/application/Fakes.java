package br.com.fiapx.notification.application;

import br.com.fiapx.notification.application.event.ProcessingStatusEvent;
import br.com.fiapx.notification.application.port.EmailSender;
import br.com.fiapx.notification.application.port.ProcessedEventStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class Fakes {

	private Fakes() {}

	public static class RecordingEmailSender implements EmailSender {

		public final List<EmailMessage> sent = new ArrayList<>();
		public boolean failing;

		@Override
		public void send(EmailMessage message) {
			if (failing) {
				throw new IllegalStateException("SMTP indisponível");
			}
			sent.add(message);
		}
	}

	public static class InMemoryProcessedEventStore implements ProcessedEventStore {

		public final Set<UUID> processed = new HashSet<>();

		@Override
		public boolean alreadyProcessed(UUID eventId) {
			return processed.contains(eventId);
		}

		@Override
		public void markProcessed(UUID eventId) {
			processed.add(eventId);
		}
	}

	public static ProcessingStatusEvent event(ProcessingStatusEvent.Status status, String email, String reason) {
		return new ProcessingStatusEvent(
			UUID.randomUUID(),
			UUID.randomUUID(),
			status,
			status == ProcessingStatusEvent.Status.COMPLETED ? 12 : null,
			null,
			null,
			reason,
			email,
			"Ana",
			"aula.mp4",
			Instant.now()
		);
	}
}
