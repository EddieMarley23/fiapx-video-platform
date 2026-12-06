package br.com.fiapx.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.notification.application.event.ProcessingStatusEvent;
import br.com.fiapx.notification.application.event.ProcessingStatusEvent.Status;
import br.com.fiapx.notification.application.port.EmailSender.EmailMessage;
import br.com.fiapx.notification.application.usecase.NotificationProperties;
import br.com.fiapx.notification.application.usecase.NotifyProcessingResultUseCase;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotifyProcessingResultUseCaseTest {

	private Fakes.RecordingEmailSender sender;
	private Fakes.InMemoryProcessedEventStore store;
	private SimpleMeterRegistry meters;

	@BeforeEach
	void setUp() {
		sender = new Fakes.RecordingEmailSender();
		store = new Fakes.InMemoryProcessedEventStore();
		meters = new SimpleMeterRegistry();
	}

	private NotifyProcessingResultUseCase useCase(boolean notifyOnSuccess) {
		return new NotifyProcessingResultUseCase(
			sender,
			store,
			new NotificationProperties(notifyOnSuccess, "http://localhost:9000"),
			meters
		);
	}

	@Test
	void failureSendsEmailWithReason() {
		boolean sent = useCase(false).handle(Fakes.event(Status.FAILED, "ana@fiapx.com", "Arquivo corrompido"));

		assertThat(sent).isTrue();
		EmailMessage email = sender.sent.getFirst();
		assertThat(email.to()).isEqualTo("ana@fiapx.com");
		assertThat(email.subject()).contains("Falha").contains("aula.mp4");
		assertThat(email.body()).contains("Olá, Ana!").contains("Arquivo corrompido").contains("http://localhost:9000");
		assertThat(meters.counter("fiapx.notifications.sent", "type", "FAILED").count()).isEqualTo(1);
	}

	@Test
	void successIsNotifiedOnlyWhenEnabled() {
		ProcessingStatusEvent completed = Fakes.event(Status.COMPLETED, "ana@fiapx.com", null);

		assertThat(useCase(false).handle(completed)).isFalse();
		assertThat(useCase(true).handle(completed)).isTrue();
		assertThat(sender.sent).singleElement().satisfies(e -> assertThat(e.body()).contains("12 frames"));
	}

	@Test
	void duplicatedEventIsNotifiedOnce() {
		ProcessingStatusEvent failed = Fakes.event(Status.FAILED, "ana@fiapx.com", "x");

		useCase(true).handle(failed);
		useCase(true).handle(failed);

		assertThat(sender.sent).hasSize(1);
	}

	@Test
	void ignoresProgressEventsAndEventsWithoutEmail() {
		assertThat(useCase(true).handle(Fakes.event(Status.PROCESSING, "ana@fiapx.com", null))).isFalse();
		assertThat(useCase(true).handle(Fakes.event(Status.FAILED, " ", "x"))).isFalse();
		assertThat(sender.sent).isEmpty();
	}

	@Test
	void smtpFailureIsRethrownAndEventIsNotMarked() {
		sender.failing = true;
		ProcessingStatusEvent failed = Fakes.event(Status.FAILED, "ana@fiapx.com", "x");

		assertThatThrownBy(() -> useCase(true).handle(failed)).isInstanceOf(IllegalStateException.class);
		assertThat(store.processed).isEmpty();
	}

	@Test
	void greetsByEmailWhenNameIsMissing() {
		ProcessingStatusEvent noName = new ProcessingStatusEvent(
			java.util.UUID.randomUUID(),
			java.util.UUID.randomUUID(),
			Status.COMPLETED,
			null,
			null,
			null,
			null,
			"bia@fiapx.com",
			null,
			"v.mp4",
			null
		);

		useCase(true).handle(noName);

		assertThat(sender.sent.getFirst().body()).contains("Olá, bia@fiapx.com!").contains("0 frames");
	}
}
