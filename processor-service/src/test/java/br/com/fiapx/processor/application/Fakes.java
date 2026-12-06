package br.com.fiapx.processor.application;

import br.com.fiapx.processor.application.event.ProcessingStatusEvent;
import br.com.fiapx.processor.application.port.FrameExtractor;
import br.com.fiapx.processor.application.port.ObjectStorage;
import br.com.fiapx.processor.application.port.StatusPublisher;
import br.com.fiapx.processor.domain.InvalidVideoException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dublês em memória, usados pelos testes unitários e pelo BDD. */
public final class Fakes {

	private Fakes() {}

	public static class InMemoryStorage implements ObjectStorage {

		public final Map<String, byte[]> objects = new HashMap<>();
		public boolean unavailable;

		@Override
		public void download(String key, Path target) {
			if (unavailable || !objects.containsKey(key)) {
				throw new IllegalStateException("storage indisponível para " + key);
			}
			write(target, objects.get(key));
		}

		@Override
		public void upload(String key, Path source, String contentType) {
			try {
				objects.put(key, Files.readAllBytes(source));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}

	/** Gera N frames, ou falha se o conteúdo do vídeo for "corrompido". */
	public static class FakeExtractor implements FrameExtractor {

		public int frames = 3;

		@Override
		public List<Path> extract(Path video, Path outputDir) {
			try {
				if (Files.readString(video).contains("corrompido")) {
					throw new InvalidVideoException("Não foi possível ler o vídeo: Invalid data found when processing input");
				}
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			List<Path> result = new ArrayList<>();
			for (int i = 1; i <= frames; i++) {
				Path frame = outputDir.resolve("frame_%04d.png".formatted(i));
				write(frame, ("frame" + i).getBytes());
				result.add(frame);
			}
			return result;
		}
	}

	public static class RecordingPublisher implements StatusPublisher {

		public final List<ProcessingStatusEvent> events = new ArrayList<>();

		@Override
		public void publish(ProcessingStatusEvent event) {
			events.add(event);
		}

		public List<ProcessingStatusEvent.Status> statuses() {
			return events.stream().map(ProcessingStatusEvent::status).toList();
		}
	}

	private static void write(Path target, byte[] content) {
		try {
			Files.write(target, content);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
