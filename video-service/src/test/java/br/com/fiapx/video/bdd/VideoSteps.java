package br.com.fiapx.video.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.video.application.Fakes;
import br.com.fiapx.video.application.event.ProcessingStatusEvent;
import br.com.fiapx.video.application.port.AuthenticatedUser;
import br.com.fiapx.video.application.usecase.UpdateProcessingStatusUseCase;
import br.com.fiapx.video.application.usecase.UploadVideosUseCase;
import br.com.fiapx.video.application.usecase.UploadedFile;
import br.com.fiapx.video.application.usecase.VideoQueryUseCase;
import br.com.fiapx.video.application.usecase.VideoView;
import br.com.fiapx.video.domain.exception.VideoNotReadyException;
import io.cucumber.java.pt.Dado;
import io.cucumber.java.pt.Então;
import io.cucumber.java.pt.Quando;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.support.TransactionOperations;

public class VideoSteps {

	private final Fakes.InMemoryVideoRepository repository = new Fakes.InMemoryVideoRepository();
	private final Fakes.InMemoryStorage storage = new Fakes.InMemoryStorage();
	private final Fakes.RecordingPublisher publisher = new Fakes.RecordingPublisher();
	private final Fakes.MapVideoListCache cache = new Fakes.MapVideoListCache();
	private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
	private final UploadVideosUseCase upload = new UploadVideosUseCase(
		repository,
		storage,
		publisher,
		cache,
		TransactionOperations.withoutTransaction(),
		Clock.systemUTC(),
		meters,
		10
	);
	private final VideoQueryUseCase query = new VideoQueryUseCase(repository, storage, cache);
	private final UpdateProcessingStatusUseCase updateStatus = new UpdateProcessingStatusUseCase(
		repository,
		cache,
		Clock.systemUTC(),
		meters
	);

	private AuthenticatedUser currentUser;
	private List<VideoView> lastUpload = List.of();
	private RuntimeException uploadError;

	private static AuthenticatedUser user(String email) {
		return new AuthenticatedUser(UUID.nameUUIDFromBytes(email.getBytes()), email, email);
	}

	private void uploadAs(AuthenticatedUser user, String... names) {
		List<UploadedFile> files = Arrays.stream(names)
			.map(String::trim)
			.map(name -> new UploadedFile(name, "video/mp4", 4, () -> new ByteArrayInputStream(new byte[] { 1, 2, 3, 4 })))
			.toList();
		try {
			lastUpload = upload.upload(user, files);
		} catch (RuntimeException e) {
			uploadError = e;
		}
	}

	private UUID idOf(String filename) {
		return repository
			.findAllByOwner(currentUser.id())
			.stream()
			.filter(v -> v.getOriginalFilename().equals(filename))
			.findFirst()
			.orElseThrow()
			.getId();
	}

	@Dado("que estou autenticado como {string}")
	public void authenticated(String email) {
		currentUser = user(email);
	}

	@Dado("que o usuário {string} enviou o vídeo {string}")
	public void otherUserUploaded(String email, String filename) {
		uploadAs(user(email), filename);
	}

	@Dado("enviei o vídeo {string}")
	public void uploadedOne(String filename) {
		uploadAs(currentUser, filename);
	}

	@Quando("envio os vídeos {string}")
	public void uploadMany(String names) {
		uploadAs(currentUser, names.split(","));
	}

	@Quando("o processador informa que começou a processar {string}")
	public void started(String filename) {
		updateStatus.apply(event(idOf(filename), ProcessingStatusEvent.Status.PROCESSING, null, null));
	}

	@Quando("o processador informa que concluiu {string} com {int} frames")
	public void completed(String filename, int frames) {
		UUID id = idOf(filename);
		storage.objects.put("frames/" + id + ".zip", new byte[] { 'P', 'K' });
		updateStatus.apply(event(id, ProcessingStatusEvent.Status.COMPLETED, frames, null));
	}

	@Quando("o processador informa que falhou ao processar {string} com o motivo {string}")
	public void failed(String filename, String reason) {
		updateStatus.apply(event(idOf(filename), ProcessingStatusEvent.Status.FAILED, null, reason));
	}

	@Então("{int} vídeos ficam com status {string}")
	public void videosWithStatus(int count, String status) {
		assertThat(lastUpload).hasSize(count).allMatch(v -> v.status().name().equals(status));
	}

	@Então("{int} eventos de processamento são enfileirados")
	public void eventsEnqueued(int count) {
		assertThat(publisher.events).hasSize(count);
	}

	@Então("o vídeo {string} aparece na listagem com status {string}")
	public void listedWithStatus(String filename, String status) {
		assertThat(query.listByOwner(currentUser.id()))
			.filteredOn(v -> v.originalFilename().equals(filename))
			.singleElement()
			.extracting(v -> v.status().name())
			.isEqualTo(status);
	}

	@Então("posso baixar o arquivo {string}")
	public void canDownload(String zipName) {
		VideoQueryUseCase.FramesDownload download = query.downloadFrames(currentUser.id(), lastUpload.getFirst().id());
		assertThat(download.filename()).isEqualTo(zipName);
	}

	@Então("não consigo baixar o vídeo {string}")
	public void cannotDownload(String filename) {
		UUID id = idOf(filename);
		assertThatThrownBy(() -> query.downloadFrames(currentUser.id(), id)).isInstanceOf(VideoNotReadyException.class);
	}

	@Então("o envio é recusado")
	public void uploadRefused() {
		assertThat(uploadError).isNotNull();
	}

	@Então("minha listagem está vazia")
	public void emptyList() {
		assertThat(query.listByOwner(currentUser.id())).isEmpty();
	}

	private static ProcessingStatusEvent event(UUID id, ProcessingStatusEvent.Status status, Integer frames, String reason) {
		String framesKey = status == ProcessingStatusEvent.Status.COMPLETED ? "frames/" + id + ".zip" : null;
		return new ProcessingStatusEvent(UUID.randomUUID(), id, status, frames, framesKey, 2L, reason, Instant.now());
	}
}
