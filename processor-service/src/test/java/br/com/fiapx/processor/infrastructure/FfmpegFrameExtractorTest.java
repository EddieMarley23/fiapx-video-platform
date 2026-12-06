package br.com.fiapx.processor.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.processor.FakeFfmpeg;
import br.com.fiapx.processor.domain.InvalidVideoException;
import br.com.fiapx.processor.infrastructure.ffmpeg.FfmpegFrameExtractor;
import br.com.fiapx.processor.infrastructure.ffmpeg.FfmpegProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

@DisabledOnOs(OS.WINDOWS)
class FfmpegFrameExtractorTest {

	private static final Path FAKE_FFMPEG = FakeFfmpeg.install();

	@TempDir
	Path tempDir;

	private FfmpegFrameExtractor extractor(Duration timeout) {
		return new FfmpegFrameExtractor(new FfmpegProperties(FAKE_FFMPEG.toString(), 1, timeout));
	}

	private Path video(String content) throws IOException {
		Path video = tempDir.resolve("source.mp4");
		Files.writeString(video, content);
		Files.createDirectories(tempDir.resolve("frames"));
		return video;
	}

	@Test
	void returnsExtractedFramesInOrder() throws IOException {
		List<Path> frames = extractor(Duration.ofSeconds(10)).extract(video("ok"), tempDir.resolve("frames"));

		assertThat(frames).extracting(p -> p.getFileName().toString()).containsExactly(
			"frame_0001.png",
			"frame_0002.png",
			"frame_0003.png"
		);
	}

	@Test
	void corruptedVideoIsInvalidWithFfmpegMessage() throws IOException {
		Path video = video("corrompido");
		Path frames = tempDir.resolve("frames");

		assertThatThrownBy(() -> extractor(Duration.ofSeconds(10)).extract(video, frames))
			.isInstanceOf(InvalidVideoException.class)
			.hasMessageContaining("Invalid data found when processing input");
	}

	@Test
	void videoWithoutFramesIsInvalid() throws IOException {
		Path video = video("vazio");
		Path frames = tempDir.resolve("frames");

		assertThatThrownBy(() -> extractor(Duration.ofSeconds(10)).extract(video, frames))
			.isInstanceOf(InvalidVideoException.class)
			.hasMessage("Nenhum frame foi extraído do vídeo");
	}

	@Test
	void slowVideoExceedsTimeout() throws IOException {
		Path video = video("lento");
		Path frames = tempDir.resolve("frames");

		assertThatThrownBy(() -> extractor(Duration.ofMillis(300)).extract(video, frames))
			.isInstanceOf(InvalidVideoException.class)
			.hasMessageContaining("tempo limite");
	}

	@Test
	void missingBinaryIsAnEnvironmentErrorNotAnInvalidVideo() throws IOException {
		FfmpegFrameExtractor broken = new FfmpegFrameExtractor(
			new FfmpegProperties("/nao/existe/ffmpeg", 1, Duration.ofSeconds(1))
		);
		Path video = video("ok");
		Path frames = tempDir.resolve("frames");

		assertThatThrownBy(() -> broken.extract(video, frames)).isInstanceOf(UncheckedIOException.class);
	}
}
