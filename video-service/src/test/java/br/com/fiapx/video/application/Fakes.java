package br.com.fiapx.video.application;

import br.com.fiapx.video.application.event.VideoUploadedEvent;
import br.com.fiapx.video.application.port.VideoEventPublisher;
import br.com.fiapx.video.application.port.VideoListCache;
import br.com.fiapx.video.application.port.VideoRepository;
import br.com.fiapx.video.application.port.VideoStorage;
import br.com.fiapx.video.application.usecase.VideoView;
import br.com.fiapx.video.domain.video.Video;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Dublês em memória das portas, usados pelos testes unitários e pelos cenários BDD. */
public final class Fakes {

	private Fakes() {}

	public static class InMemoryVideoRepository implements VideoRepository {

		public final Map<UUID, Video> videos = new LinkedHashMap<>();

		@Override
		public Video save(Video video) {
			videos.put(video.getId(), video);
			return video;
		}

		@Override
		public Optional<Video> findById(UUID id) {
			return Optional.ofNullable(videos.get(id));
		}

		@Override
		public List<Video> findAllByOwner(UUID ownerId) {
			return videos
				.values()
				.stream()
				.filter(v -> v.getOwnerId().equals(ownerId))
				.sorted(Comparator.comparing(Video::getCreatedAt).reversed())
				.toList();
		}
	}

	public static class InMemoryStorage implements VideoStorage {

		public final Map<String, byte[]> objects = new HashMap<>();

		@Override
		public void store(String key, InputStream content, long size, String contentType) {
			try {
				objects.put(key, content.readAllBytes());
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		@Override
		public InputStream open(String key) {
			return new ByteArrayInputStream(objects.get(key));
		}
	}

	public static class RecordingPublisher implements VideoEventPublisher {

		public final List<VideoUploadedEvent> events = new ArrayList<>();

		@Override
		public void publish(VideoUploadedEvent event) {
			events.add(event);
		}
	}

	public static class MapVideoListCache implements VideoListCache {

		public final Map<UUID, List<VideoView>> entries = new HashMap<>();
		public int hits;

		@Override
		public Optional<List<VideoView>> get(UUID ownerId) {
			Optional<List<VideoView>> cached = Optional.ofNullable(entries.get(ownerId));
			if (cached.isPresent()) {
				hits++;
			}
			return cached;
		}

		@Override
		public void put(UUID ownerId, List<VideoView> videos) {
			entries.put(ownerId, videos);
		}

		@Override
		public void evict(UUID ownerId) {
			entries.remove(ownerId);
		}
	}
}
