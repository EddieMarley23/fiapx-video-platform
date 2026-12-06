package br.com.fiapx.processor.application.port;

import br.com.fiapx.processor.application.event.ProcessingStatusEvent;

public interface StatusPublisher {
	/** Só retorna depois que o broker confirmou o recebimento. */
	void publish(ProcessingStatusEvent event);
}
