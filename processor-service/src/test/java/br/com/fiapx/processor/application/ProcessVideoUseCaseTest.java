package br.com.fiapx.processor.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.processor.application.event.ProcessingStatusEvent;
import br.com.fiapx.processor.application.event.ProcessingStatusEvent.Status;
import br.com.fiapx.processor.application.event.VideoUploadedEvent;
import br.com.fiapx.processor.application.usecase.ProcessVideoUseCase;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessVideoUseCaseTest {

	@TempDir
	Path workDir;

	private Fakes.InMemoryStorage storage;
	private Fakes.FakeExtractor extractor;
	private Fakes.RecordingPublisher publisher;
	private SimpleMeterRegistry meters;
	private ProcessVideoUseCase useCase;

	@BeforeEach
	void setUp() {
		storage = new Fakes.InMemoryStorage();
		extractor = new Fakes.FakeExtractor();
		publisher = new Fakes.RecordingPublisher();
		meters = new SimpleMeterRegistry();
		useCase = new ProcessVideoUseCase(storage, extractor, publisher, Clock.systemUTC(), meters, workDir);
	}

	private VideoUploadedEvent uploaded(String content) {
		UUID videoId = UUID.randomUUID();
		UUID ownerId = UUID.randomUUID();
		String key = "videos/%s/%s/source.mp4".formatted(ownerId, videoId);
		storage.objects.put(key, content.getBytes());
		return new VideoUploadedEvent(UUID.randomUUID(), videoId, ownerId, "ana@fiapx.com", "Ana", "aula.mp4", key, Instant.now());
	}

	@Test
	void extractsFramesZipsAndPublishesProgress() throws IOException {
		VideoUploadedEvent event = uploaded("video-ok");

		useCase.process(event);

		assertThat(publisher.statuses()).containsExactly(Status.PROCESSING, Status.COMPLETED);
		ProcessingStatusEvent completed = publisher.events.getLast();
		assertThat(completed.frameCount()).isEqualTo(3);
		assertThat(completed.framesKey()).isEqualTo("frames/%s/%s/frames.zip".formatted(event.ownerId(), event.videoId()));
		assertThat(completed.ownerEmail()).isEqualTo("ana@fiapx.com");
		assertThat(completed.originalFilename()).isEqualTo("aula.mp4");

		byte[] zip = storage.objects.get(completed.framesKey());
		assertThat(completed.framesSizeBytes()).isEqualTo(zip.length);
		assertThat(zipEntries(zip)).containsExactly("frame_0001.png", "frame_0002.png", "frame_0003.png");

		assertThat(meters.counter("fiapx.video.frames.extracted").count()).isEqualTo(3);
		assertThat(meters.timer("fiapx.video.processing", "outcome", "completed").count()).isEqualTo(1);
		assertThat(Files.list(workDir)).as("arquivos temporários removidos").isEmpty();
	}

	@Test
	void invalidVideoPublishesFailedWithoutRetry() {
		VideoUploadedEvent event = uploaded("corrompido");

		useCase.process(event);

		assertThat(publisher.statuses()).containsExactly(Status.PROCESSING, Status.FAILED);
		assertThat(publisher.events.getLast().failureReason()).contains("Invalid data");
		assertThat(meters.timer("fiapx.video.processing", "outcome", "invalid").count()).isEqualTo(1);
	}

	@Test
	void infrastructureFailureIsRethrownForRetry() throws IOException {
		VideoUploadedEvent event = uploaded("video-ok");
		storage.unavailable = true;

		assertThatThrownBy(() -> useCase.process(event)).isInstanceOf(IllegalStateException.class);
		assertThat(publisher.statuses()).containsExactly(Status.PROCESSING);
		assertThat(meters.timer("fiapx.video.processing", "outcome", "error").count()).isEqualTo(1);
		assertThat(Files.list(workDir)).isEmpty();
	}

	@Test
	void deadLetteredVideoIsReportedAsFailed() {
		VideoUploadedEvent event = uploaded("video-ok");

		useCase.failAfterRetries(event);

		assertThat(publisher.statuses()).containsExactly(Status.FAILED);
		assertThat(publisher.events.getFirst().failureReason()).contains("várias tentativas");
		assertThat(meters.counter("fiapx.video.processing.dead-lettered").count()).isEqualTo(1);
	}

	@Test
	void reprocessingTheSameVideoProducesTheSameEventIds() {
		VideoUploadedEvent event = uploaded("video-ok");

		useCase.process(event);
		useCase.process(event);

		assertThat(publisher.events.get(0).eventId()).isEqualTo(publisher.events.get(2).eventId());
		assertThat(publisher.events.get(1).eventId()).isEqualTo(publisher.events.get(3).eventId());
		assertThat(publisher.events.get(0).eventId()).isNotEqualTo(publisher.events.get(1).eventId());
	}

	private static List<String> zipEntries(byte[] zip) throws IOException {
		List<String> names = new ArrayList<>();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				names.add(entry.getName());
			}
		}
		return names;
	}
}
