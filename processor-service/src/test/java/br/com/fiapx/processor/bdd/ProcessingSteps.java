package br.com.fiapx.processor.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fiapx.processor.application.Fakes;
import br.com.fiapx.processor.application.event.ProcessingStatusEvent;
import br.com.fiapx.processor.application.event.VideoUploadedEvent;
import br.com.fiapx.processor.application.usecase.ProcessVideoUseCase;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.ZipInputStream;

public class ProcessingSteps {

	private final Fakes.InMemoryStorage storage = new Fakes.InMemoryStorage();
	private final Fakes.FakeExtractor extractor = new Fakes.FakeExtractor();
	private final Fakes.RecordingPublisher publisher = new Fakes.RecordingPublisher();
	private final ProcessVideoUseCase useCase;
	private VideoUploadedEvent event;

	public ProcessingSteps() throws IOException {
		useCase = new ProcessVideoUseCase(
			storage,
			extractor,
			publisher,
			Clock.systemUTC(),
			new SimpleMeterRegistry(),
			Files.createTempDirectory("bdd-processor")
		);
	}

	private void enqueue(String content) {
		UUID videoId = UUID.randomUUID();
		String key = "videos/u/" + videoId + "/source.mp4";
		storage.objects.put(key, content.getBytes());
		event = new VideoUploadedEvent(UUID.randomUUID(), videoId, UUID.randomUUID(), "ana@fiapx.com", "Ana", "aula.mp4", key, Instant.now());
	}

	@Dado("um vídeo válido que gera {int} frames na fila")
	public void validVideo(int frames) {
		extractor.frames = frames;
		enqueue("video-ok");
	}

	@Dado("um vídeo corrompido na fila")
	public void corruptedVideo() {
		enqueue("corrompido");
	}

	@Quando("o worker processa o vídeo")
	public void process() {
		useCase.process(event);
	}

	@Quando("o vídeo esgota as tentativas e cai na fila de mensagens mortas")
	public void deadLetter() {
		useCase.failAfterRetries(event);
	}

	@Então("são publicados os status {string}")
	public void publishedStatuses(String statuses) {
		assertThat(publisher.statuses())
			.extracting(Enum::name)
			.containsExactlyElementsOf(Arrays.stream(statuses.split(",")).map(String::trim).toList());
	}

	@Então("o .zip com {int} frames fica disponível no storage")
	public void zipAvailable(int frames) throws IOException {
		ProcessingStatusEvent completed = publisher.events.getLast();
		int entries = 0;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(storage.objects.get(completed.framesKey())))) {
			while (zip.getNextEntry() != null) {
				entries++;
			}
		}
		assertThat(entries).isEqualTo(frames).isEqualTo(completed.frameCount());
	}

	@Então("o motivo da falha é informado com o e-mail do dono do vídeo")
	public void failureReported() {
		ProcessingStatusEvent failed = publisher.events.getLast();
		assertThat(failed.failureReason()).isNotBlank();
		assertThat(failed.ownerEmail()).isEqualTo("ana@fiapx.com");
	}
}
