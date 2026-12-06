package br.com.fiapx.video.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.video.application.event.ProcessingStatusEvent;
import br.com.fiapx.video.application.event.VideoUploadedEvent;
import br.com.fiapx.video.application.port.AuthenticatedUser;
import br.com.fiapx.video.application.usecase.UpdateProcessingStatusUseCase;
import br.com.fiapx.video.application.usecase.UploadVideosUseCase;
import br.com.fiapx.video.application.usecase.UploadedFile;
import br.com.fiapx.video.application.usecase.VideoQueryUseCase;
import br.com.fiapx.video.application.usecase.VideoView;
import br.com.fiapx.video.domain.exception.InvalidUploadException;
import br.com.fiapx.video.domain.exception.UnsupportedVideoFormatException;
import br.com.fiapx.video.domain.exception.VideoNotFoundException;
import br.com.fiapx.video.domain.exception.VideoNotReadyException;
import br.com.fiapx.video.domain.video.VideoStatus;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class VideoUseCasesTest {

	private final AuthenticatedUser ana = new AuthenticatedUser(UUID.randomUUID(), "ana@fiapx.com", "Ana");
	private final AuthenticatedUser bruno = new AuthenticatedUser(UUID.randomUUID(), "bruno@fiapx.com", "Bruno");

	private Fakes.InMemoryVideoRepository repository;
	private Fakes.InMemoryStorage storage;
	private Fakes.RecordingPublisher publisher;
	private Fakes.MapVideoListCache cache;
	private SimpleMeterRegistry meters;
	private UploadVideosUseCase upload;
	private VideoQueryUseCase query;
	private UpdateProcessingStatusUseCase updateStatus;

	@BeforeEach
	void setUp() {
		repository = new Fakes.InMemoryVideoRepository();
		storage = new Fakes.InMemoryStorage();
		publisher = new Fakes.RecordingPublisher();
		cache = new Fakes.MapVideoListCache();
		meters = new SimpleMeterRegistry();
		Clock clock = Clock.systemUTC();
		upload = new UploadVideosUseCase(
			repository,
			storage,
			publisher,
			cache,
			TransactionOperations.withoutTransaction(),
			clock,
			meters,
			3
		);
		query = new VideoQueryUseCase(repository, storage, cache);
		updateStatus = new UpdateProcessingStatusUseCase(repository, cache, clock, meters);
	}

	static UploadedFile file(String name, String content) {
		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		return new UploadedFile(name, "video/mp4", bytes.length, () -> new ByteArrayInputStream(bytes));
	}

	@Test
	void uploadsSeveralVideosAndEnqueuesOneEventEach() {
		List<VideoView> videos = upload.upload(ana, List.of(file("a.mp4", "aaa"), file("b.mkv", "bbbb")));

		assertThat(videos).hasSize(2).allMatch(v -> v.status() == VideoStatus.PENDING);
		assertThat(storage.objects).hasSize(2);
		assertThat(publisher.events)
			.extracting(VideoUploadedEvent::videoId)
			.containsExactlyInAnyOrderElementsOf(videos.stream().map(VideoView::id).toList());
		VideoUploadedEvent event = publisher.events.getFirst();
		assertThat(event.ownerEmail()).isEqualTo("ana@fiapx.com");
		assertThat(event.storageKey()).startsWith("videos/" + ana.id() + "/").endsWith("/source.mp4");
		assertThat(meters.counter("fiapx.videos.uploaded").count()).isEqualTo(2);
	}

	@Test
	void rejectsWholeBatchWhenOneFileIsInvalid() {
		assertThatThrownBy(() -> upload.upload(ana, List.of(file("a.mp4", "a"), file("foto.png", "p")))).isInstanceOf(
			UnsupportedVideoFormatException.class
		);
		assertThat(storage.objects).isEmpty();
		assertThat(publisher.events).isEmpty();
	}

	@Test
	void validatesFileCountAndEmptyFiles() {
		List<UploadedFile> tooMany = IntStream.range(0, 4).mapToObj(i -> file(i + ".mp4", "x")).toList();

		assertThatThrownBy(() -> upload.upload(ana, tooMany)).isInstanceOf(InvalidUploadException.class);
		assertThatThrownBy(() -> upload.upload(ana, Collections.emptyList())).isInstanceOf(InvalidUploadException.class);
		assertThatThrownBy(() -> upload.upload(ana, List.of(file("vazio.mp4", "")))).isInstanceOf(
			InvalidUploadException.class
		);
	}

	@Test
	void wrapsReadFailures() {
		UploadedFile broken = new UploadedFile("a.mp4", "video/mp4", 10, () -> {
			throw new IOException("disco cheio");
		});

		assertThatThrownBy(() -> upload.upload(ana, List.of(broken))).hasMessageContaining("a.mp4");
	}

	@Test
	void listsOnlyOwnVideosAndUsesCache() {
		upload.upload(ana, List.of(file("a.mp4", "a")));
		upload.upload(bruno, List.of(file("b.mp4", "b")));

		assertThat(query.listByOwner(ana.id())).extracting(VideoView::originalFilename).containsExactly("a.mp4");
		assertThat(query.listByOwner(ana.id())).hasSize(1);
		assertThat(cache.hits).isEqualTo(1);
	}

	@Test
	void statusEventsUpdateVideoAndInvalidateCache() {
		UUID id = upload.upload(ana, List.of(file("a.mp4", "a"))).getFirst().id();
		query.listByOwner(ana.id());

		updateStatus.apply(event(id, ProcessingStatusEvent.Status.PROCESSING));
		assertThat(cache.entries).doesNotContainKey(ana.id());
		assertThat(query.get(ana.id(), id).status()).isEqualTo(VideoStatus.PROCESSING);

		storage.objects.put("frames/a.zip", "zip".getBytes(StandardCharsets.UTF_8));
		updateStatus.apply(
			new ProcessingStatusEvent(
				UUID.randomUUID(),
				id,
				ProcessingStatusEvent.Status.COMPLETED,
				7,
				"frames/a.zip",
				3L,
				null,
				Instant.now()
			)
		);

		VideoView done = query.listByOwner(ana.id()).getFirst();
		assertThat(done.status()).isEqualTo(VideoStatus.COMPLETED);
		assertThat(done.frameCount()).isEqualTo(7);
		VideoQueryUseCase.FramesDownload download = query.downloadFrames(ana.id(), id);
		assertThat(download.filename()).isEqualTo("a_frames.zip");
		assertThat(meters.counter("fiapx.videos.status.changed", "status", "COMPLETED").count()).isEqualTo(1);
	}

	@Test
	void duplicatedAndUnknownEventsAreIgnored() {
		UUID id = upload.upload(ana, List.of(file("a.mp4", "a"))).getFirst().id();
		ProcessingStatusEvent failed = new ProcessingStatusEvent(
			UUID.randomUUID(),
			id,
			ProcessingStatusEvent.Status.FAILED,
			null,
			null,
			null,
			"vídeo corrompido",
			Instant.now()
		);

		updateStatus.apply(failed);
		updateStatus.apply(failed);
		updateStatus.apply(event(id, ProcessingStatusEvent.Status.PROCESSING));
		updateStatus.apply(event(UUID.randomUUID(), ProcessingStatusEvent.Status.PROCESSING));

		VideoView view = query.get(ana.id(), id);
		assertThat(view.status()).isEqualTo(VideoStatus.FAILED);
		assertThat(view.failureReason()).isEqualTo("vídeo corrompido");
		assertThat(meters.counter("fiapx.videos.status.changed", "status", "FAILED").count()).isEqualTo(1);
	}

	@Test
	void completedEventWithoutCountsDefaultsToZero() {
		UUID id = upload.upload(ana, List.of(file("a.mp4", "a"))).getFirst().id();

		updateStatus.apply(
			new ProcessingStatusEvent(UUID.randomUUID(), id, ProcessingStatusEvent.Status.COMPLETED, null, "k", null, null, null)
		);

		assertThat(query.get(ana.id(), id).frameCount()).isZero();
	}

	@Test
	void cannotSeeOrDownloadOthersVideosNorUnfinishedOnes() {
		UUID id = upload.upload(ana, List.of(file("a.mp4", "a"))).getFirst().id();

		assertThatThrownBy(() -> query.get(bruno.id(), id)).isInstanceOf(VideoNotFoundException.class);
		assertThatThrownBy(() -> query.downloadFrames(bruno.id(), id)).isInstanceOf(VideoNotFoundException.class);
		assertThatThrownBy(() -> query.downloadFrames(ana.id(), id)).isInstanceOf(VideoNotReadyException.class);
	}

	private static ProcessingStatusEvent event(UUID videoId, ProcessingStatusEvent.Status status) {
		return new ProcessingStatusEvent(UUID.randomUUID(), videoId, status, null, null, null, null, Instant.now());
	}
}
