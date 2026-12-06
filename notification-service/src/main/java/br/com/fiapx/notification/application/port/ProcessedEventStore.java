package br.com.fiapx.notification.application.port;

import java.util.UUID;

/** Lembra quais eventos já geraram notificação, para uma reentrega não mandar e-mail duplicado. */
public interface ProcessedEventStore {
	boolean alreadyProcessed(UUID eventId);

	void markProcessed(UUID eventId);
}
