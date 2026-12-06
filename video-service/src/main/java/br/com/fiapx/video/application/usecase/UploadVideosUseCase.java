package br.com.fiapx.video.application.usecase;

import br.com.fiapx.video.application.event.VideoUploadedEvent;
import br.com.fiapx.video.application.port.AuthenticatedUser;
import br.com.fiapx.video.application.port.VideoEventPublisher;
import br.com.fiapx.video.application.port.VideoListCache;
import br.com.fiapx.video.application.port.VideoRepository;
import br.com.fiapx.video.application.port.VideoStorage;
import br.com.fiapx.video.domain.exception.InvalidUploadException;
import br.com.fiapx.video.domain.video.Video;
import br.com.fiapx.video.domain.video.VideoFormat;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Recebe um ou mais vídeos e os coloca na fila de processamento.
 *
 * <p>Ordem pensada para não perder nada em picos:
 * <ol>
 *   <li>valida todos os arquivos antes de gravar qualquer um;</li>
 *   <li>grava cada vídeo no object storage (fora de transação: upload pode ser demorado);</li>
 *   <li>numa transação curta, salva os vídeos como PENDING e os eventos no outbox.</li>
 * </ol>
 * A resposta (202) só sai depois do passo 3; dali em diante o outbox garante a entrega ao broker,
 * e o broker (fila durável) segura o pico até os workers darem conta.
 */
@Service
public class UploadVideosUseCase {

	private final VideoRepository repository;
	private final VideoStorage storage;
	private final VideoEventPublisher eventPublisher;
	private final VideoListCache listCache;
	private final TransactionOperations transactions;
	private final Clock clock;
	private final MeterRegistry meterRegistry;
	private final int maxFilesPerUpload;

	@SuppressWarnings("java:S107")
	public UploadVideosUseCase(
		VideoRepository repository,
		VideoStorage storage,
		VideoEventPublisher eventPublisher,
		VideoListCache listCache,
		TransactionOperations transactions,
		Clock clock,
		MeterRegistry meterRegistry,
		@Value("${app.upload.max-files-per-request:10}") int maxFilesPerUpload
	) {
		this.repository = repository;
		this.storage = storage;
		this.eventPublisher = eventPublisher;
		this.listCache = listCache;
		this.transactions = transactions;
		this.clock = clock;
		this.meterRegistry = meterRegistry;
		this.maxFilesPerUpload = maxFilesPerUpload;
	}

	public List<VideoView> upload(AuthenticatedUser owner, List<UploadedFile> files) {
		validate(files);

		List<Video> videos = new ArrayList<>();
		for (UploadedFile file : files) {
			String extension = VideoFormat.requireSupportedExtension(file.filename());
			UUID videoId = UUID.randomUUID();
			String storageKey = "videos/%s/%s/source.%s".formatted(owner.id(), videoId, extension);
			try (InputStream content = file.content().open()) {
				storage.store(storageKey, content, file.size(), file.contentType());
			} catch (IOException e) {
				throw new UncheckedIOException("Falha ao ler o arquivo enviado " + file.filename(), e);
			}
			videos.add(
				Video.register(videoId, owner.id(), owner.email(), file.filename(), file.size(), storageKey, Instant.now(clock))
			);
		}

		List<VideoView> saved = transactions.execute(status -> {
			List<VideoView> views = new ArrayList<>();
			for (Video video : videos) {
				Video persisted = repository.save(video);
				eventPublisher.publish(toEvent(persisted, owner));
				views.add(VideoView.from(persisted));
			}
			return views;
		});

		listCache.evict(owner.id());
		meterRegistry.counter("fiapx.videos.uploaded").increment(videos.size());
		return saved;
	}

	private void validate(List<UploadedFile> files) {
		if (files == null || files.isEmpty()) {
			throw new InvalidUploadException("Envie ao menos um vídeo no campo 'files'");
		}
		if (files.size() > maxFilesPerUpload) {
			throw new InvalidUploadException("Envie no máximo " + maxFilesPerUpload + " vídeos por requisição");
		}
		for (UploadedFile file : files) {
			VideoFormat.requireSupportedExtension(file.filename());
			if (file.size() <= 0) {
				throw new InvalidUploadException("O arquivo '" + file.filename() + "' está vazio");
			}
		}
	}

	private VideoUploadedEvent toEvent(Video video, AuthenticatedUser owner) {
		return new VideoUploadedEvent(
			UUID.randomUUID(),
			video.getId(),
			video.getOwnerId(),
			owner.email(),
			owner.name(),
			video.getOriginalFilename(),
			video.getStorageKey(),
			Instant.now(clock)
		);
	}
}
