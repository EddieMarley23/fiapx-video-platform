package br.com.fiapx.processor.application.usecase;

import br.com.fiapx.processor.application.event.ProcessingStatusEvent;
import br.com.fiapx.processor.application.event.ProcessingStatusEvent.Status;
import br.com.fiapx.processor.application.event.VideoUploadedEvent;
import br.com.fiapx.processor.application.port.FrameExtractor;
import br.com.fiapx.processor.application.port.ObjectStorage;
import br.com.fiapx.processor.application.port.StatusPublisher;
import br.com.fiapx.processor.domain.InvalidVideoException;
import br.com.fiapx.processor.domain.ZipPackager;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Processa um vídeo: baixa do storage, extrai os frames, gera o .zip, sobe o .zip e publica o
 * resultado.
 *
 * <ul>
 *   <li>Vídeo inválido ({@link InvalidVideoException}): publica FAILED e termina normalmente — a
 *       mensagem é confirmada, não há o que tentar de novo.</li>
 *   <li>Falha de infraestrutura (storage, broker, disco): a exceção sobe, a mensagem volta para a
 *       fila e é tentada de novo; esgotadas as tentativas, vai para a DLQ e
 *       {@link #failAfterRetries} publica FAILED.</li>
 * </ul>
 *
 * Os ids dos eventos são determinísticos (vídeo + status): se a mesma mensagem for processada duas
 * vezes, os consumidores reconhecem a duplicata (o usuário não recebe dois e-mails).
 */
@Service
public class ProcessVideoUseCase {

	private static final Logger log = LoggerFactory.getLogger(ProcessVideoUseCase.class);

	private final ObjectStorage storage;
	private final FrameExtractor frameExtractor;
	private final StatusPublisher publisher;
	private final Clock clock;
	private final MeterRegistry meterRegistry;
	private final Path workDir;
	private final AtomicInteger activeJobs = new AtomicInteger();

	public ProcessVideoUseCase(
		ObjectStorage storage,
		FrameExtractor frameExtractor,
		StatusPublisher publisher,
		Clock clock,
		MeterRegistry meterRegistry,
		@Value("${app.work-dir:${java.io.tmpdir}/fiapx-processor}") Path workDir
	) {
		this.storage = storage;
		this.frameExtractor = frameExtractor;
		this.publisher = publisher;
		this.clock = clock;
		this.meterRegistry = meterRegistry;
		this.workDir = workDir;
		meterRegistry.gauge("fiapx.video.processing.active", activeJobs);
	}

	public void process(VideoUploadedEvent event) {
		activeJobs.incrementAndGet();
		Timer.Sample sample = Timer.start(meterRegistry);
		String outcome = "completed";
		Path jobDir = null;
		try {
			publisher.publish(statusEvent(event, Status.PROCESSING, null, null, null, null));
			jobDir = Files.createDirectories(workDir.resolve(event.videoId().toString()));

			Path video = jobDir.resolve("source" + extensionOf(event.storageKey()));
			storage.download(event.storageKey(), video);

			Path framesDir = Files.createDirectories(jobDir.resolve("frames"));
			List<Path> frames = frameExtractor.extract(video, framesDir);
			Path zip = jobDir.resolve("frames.zip");
			long zipSize = ZipPackager.zip(frames, zip);

			String framesKey = "frames/%s/%s/frames.zip".formatted(event.ownerId(), event.videoId());
			storage.upload(framesKey, zip, "application/zip");

			publisher.publish(statusEvent(event, Status.COMPLETED, frames.size(), framesKey, zipSize, null));
			meterRegistry.counter("fiapx.video.frames.extracted").increment(frames.size());
			log.info("Vídeo {} processado: {} frames, zip de {} bytes", event.videoId(), frames.size(), zipSize);
		} catch (InvalidVideoException e) {
			outcome = "invalid";
			log.warn("Vídeo {} inválido: {}", event.videoId(), e.getMessage());
			publisher.publish(statusEvent(event, Status.FAILED, null, null, null, e.getMessage()));
		} catch (IOException e) {
			outcome = "error";
			throw new UncheckedIOException("Falha de disco ao processar o vídeo " + event.videoId(), e);
		} catch (RuntimeException e) {
			outcome = "error";
			throw e;
		} finally {
			deleteRecursively(jobDir);
			activeJobs.decrementAndGet();
			sample.stop(meterRegistry.timer("fiapx.video.processing", "outcome", outcome));
		}
	}

	/** Chamado para mensagens que esgotaram as tentativas e caíram na DLQ. */
	public void failAfterRetries(VideoUploadedEvent event) {
		log.error("Vídeo {} esgotou as tentativas de processamento", event.videoId());
		publisher.publish(
			statusEvent(
				event,
				Status.FAILED,
				null,
				null,
				null,
				"Não foi possível processar o vídeo após várias tentativas. Tente enviá-lo novamente."
			)
		);
		meterRegistry.counter("fiapx.video.processing.dead-lettered").increment();
	}

	private ProcessingStatusEvent statusEvent(
		VideoUploadedEvent source,
		Status status,
		Integer frameCount,
		String framesKey,
		Long framesSize,
		String failureReason
	) {
		UUID eventId = UUID.nameUUIDFromBytes((source.videoId() + ":" + status).getBytes(StandardCharsets.UTF_8));
		return new ProcessingStatusEvent(
			eventId,
			source.videoId(),
			status,
			frameCount,
			framesKey,
			framesSize,
			failureReason,
			source.ownerEmail(),
			source.ownerName(),
			source.originalFilename(),
			Instant.now(clock)
		);
	}

	private static String extensionOf(String key) {
		int dot = key.lastIndexOf('.');
		return dot < 0 ? "" : key.substring(dot);
	}

	private static void deleteRecursively(Path dir) {
		if (dir == null || !Files.exists(dir)) {
			return;
		}
		try (Stream<Path> paths = Files.walk(dir)) {
			paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
		} catch (IOException e) {
			log.warn("Não foi possível limpar {}: {}", dir, e.getMessage());
		}
	}
}
