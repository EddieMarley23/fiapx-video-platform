package br.com.fiapx.processor.infrastructure.ffmpeg;

import br.com.fiapx.processor.application.port.FrameExtractor;
import br.com.fiapx.processor.domain.InvalidVideoException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Extrai frames chamando o ffmpeg (mesmo comando do projeto base: {@code -vf fps=1}).
 *
 * <p>A saída do processo vai para um arquivo, não para um pipe: com pipe, um vídeo que gera muito
 * log poderia travar o ffmpeg com o buffer cheio.
 */
@Component
public class FfmpegFrameExtractor implements FrameExtractor {

	private final FfmpegProperties properties;

	public FfmpegFrameExtractor(FfmpegProperties properties) {
		this.properties = properties;
	}

	@Override
	public List<Path> extract(Path video, Path outputDir) {
		Path log = outputDir.resolveSibling("ffmpeg.log");
		ProcessBuilder builder = new ProcessBuilder(
			properties.binary(),
			"-hide_banner",
			"-loglevel",
			"error",
			"-i",
			video.toString(),
			"-vf",
			"fps=" + String.format(Locale.ROOT, "%s", properties.fps()),
			"-y",
			outputDir.resolve("frame_%04d.png").toString()
		)
			.redirectErrorStream(true)
			.redirectOutput(log.toFile());

		Process process;
		try {
			process = builder.start();
		} catch (IOException e) {
			// ffmpeg ausente/inacessível é problema do ambiente, não do vídeo: deixa tentar de novo.
			throw new UncheckedIOException("Não foi possível executar o ffmpeg", e);
		}

		try {
			if (!process.waitFor(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
				process.destroyForcibly();
				throw new InvalidVideoException(
					"O processamento excedeu o tempo limite de " + properties.timeout().toMinutes() + " minuto(s)"
				);
			}
		} catch (InterruptedException e) {
			process.destroyForcibly();
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Processamento interrompido", e);
		}

		if (process.exitValue() != 0) {
			throw new InvalidVideoException("Não foi possível ler o vídeo: " + lastLine(log));
		}

		List<Path> frames = listFrames(outputDir);
		if (frames.isEmpty()) {
			throw new InvalidVideoException("Nenhum frame foi extraído do vídeo");
		}
		return frames;
	}

	private static List<Path> listFrames(Path dir) {
		try (Stream<Path> files = Files.list(dir)) {
			return files.filter(f -> f.getFileName().toString().endsWith(".png")).sorted().toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static String lastLine(Path log) {
		try {
			List<String> lines = Files.readAllLines(log).stream().filter(l -> !l.isBlank()).toList();
			return lines.isEmpty() ? "erro desconhecido" : lines.getLast().trim();
		} catch (IOException e) {
			return "erro desconhecido";
		}
	}
}
