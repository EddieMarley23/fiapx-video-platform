package br.com.fiapx.video.application.usecase;

import br.com.fiapx.video.application.event.ProcessingStatusEvent;
import br.com.fiapx.video.application.port.VideoListCache;
import br.com.fiapx.video.application.port.VideoRepository;
import br.com.fiapx.video.domain.video.Video;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aplica no vídeo os eventos de andamento publicados pelo processor-service. Idempotente. */
@Service
public class UpdateProcessingStatusUseCase {

	private static final Logger log = LoggerFactory.getLogger(UpdateProcessingStatusUseCase.class);

	private final VideoRepository repository;
	private final VideoListCache listCache;
	private final Clock clock;
	private final MeterRegistry meterRegistry;

	public UpdateProcessingStatusUseCase(
		VideoRepository repository,
		VideoListCache listCache,
		Clock clock,
		MeterRegistry meterRegistry
	) {
		this.repository = repository;
		this.listCache = listCache;
		this.clock = clock;
		this.meterRegistry = meterRegistry;
	}

	@Transactional
	public void apply(ProcessingStatusEvent event) {
		Video video = repository.findById(event.videoId()).orElse(null);
		if (video == null) {
			log.warn("Evento {} ignorado: vídeo {} não existe", event.eventId(), event.videoId());
			return;
		}

		Instant now = Instant.now(clock);
		boolean changed = switch (event.status()) {
			case PROCESSING -> video.startProcessing(now);
			case COMPLETED -> video.complete(
				event.frameCount() == null ? 0 : event.frameCount(),
				event.framesKey(),
				event.framesSizeBytes() == null ? 0 : event.framesSizeBytes(),
				now
			);
			case FAILED -> video.fail(event.failureReason(), now);
		};

		if (!changed) {
			log.info("Evento {} ({}) ignorado: vídeo {} já está {}", event.eventId(), event.status(), video.getId(), video.getStatus());
			return;
		}

		repository.save(video);
		listCache.evict(video.getOwnerId());
		meterRegistry.counter("fiapx.videos.status.changed", "status", video.getStatus().name()).increment();
		log.info("Vídeo {} agora está {}", video.getId(), video.getStatus());
	}
}
