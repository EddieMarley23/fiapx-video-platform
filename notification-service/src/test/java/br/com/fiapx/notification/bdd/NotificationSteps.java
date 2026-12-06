package br.com.fiapx.notification.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fiapx.notification.application.Fakes;
import br.com.fiapx.notification.application.event.ProcessingStatusEvent;
import br.com.fiapx.notification.application.event.ProcessingStatusEvent.Status;
import br.com.fiapx.notification.application.usecase.NotificationProperties;
import br.com.fiapx.notification.application.usecase.NotifyProcessingResultUseCase;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.UUID;

public class NotificationSteps {

	private final Fakes.RecordingEmailSender sender = new Fakes.RecordingEmailSender();
	private final NotifyProcessingResultUseCase useCase = new NotifyProcessingResultUseCase(
		sender,
		new Fakes.InMemoryProcessedEventStore(),
		new NotificationProperties(true, "http://localhost:9000"),
		new SimpleMeterRegistry()
	);
	private ProcessingStatusEvent lastEvent;

	private void deliver(Status status, String filename, String email, String reason) {
		lastEvent = new ProcessingStatusEvent(
			UUID.randomUUID(),
			UUID.randomUUID(),
			status,
			status == Status.COMPLETED ? 10 : null,
			null,
			null,
			reason,
			email,
			"Ana",
			filename,
			Instant.now()
		);
		useCase.handle(lastEvent);
	}

	@Quando("o processamento do vídeo {string} de {string} falha com o motivo {string}")
	public void failed(String filename, String email, String reason) {
		deliver(Status.FAILED, filename, email, reason);
	}

	@Quando("o processamento do vídeo {string} de {string} é concluído")
	public void completed(String filename, String email) {
		deliver(Status.COMPLETED, filename, email, null);
	}

	@Quando("o mesmo evento é entregue novamente")
	public void redelivered() {
		useCase.handle(lastEvent);
	}

	@Então("{string} recebe {int} e-mail com o assunto contendo {string}")
	public void receives(String email, int count, String subjectPart) {
		assertThat(sender.sent)
			.hasSize(count)
			.allSatisfy(m -> {
				assertThat(m.to()).isEqualTo(email);
				assertThat(m.subject()).contains(subjectPart);
			});
	}

	@Então("o e-mail informa o motivo {string}")
	public void informsReason(String reason) {
		assertThat(sender.sent.getLast().body()).contains(reason);
	}
}
