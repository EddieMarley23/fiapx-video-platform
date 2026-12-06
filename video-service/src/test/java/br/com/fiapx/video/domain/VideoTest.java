package br.com.fiapx.video.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fiapx.video.domain.exception.UnsupportedVideoFormatException;
import br.com.fiapx.video.domain.video.Video;
import br.com.fiapx.video.domain.video.VideoFormat;
import br.com.fiapx.video.domain.video.VideoStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VideoTest {

	private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");
	private static final Instant T1 = T0.plusSeconds(5);

	private Video newVideo() {
		return Video.register(UUID.randomUUID(), UUID.randomUUID(), "a@b.com", "aula.final.mp4", 10, "key", T0);
	}

	@Test
	void startsPending() {
		Video video = newVideo();

		assertThat(video.getStatus()).isEqualTo(VideoStatus.PENDING);
		assertThat(video.isDownloadable()).isFalse();
		assertThat(video.getCreatedAt()).isEqualTo(video.getUpdatedAt());
	}

	@Test
	void followsHappyPath() {
		Video video = newVideo();

		assertThat(video.startProcessing(T1)).isTrue();
		assertThat(video.getStatus()).isEqualTo(VideoStatus.PROCESSING);
		assertThat(video.complete(42, "frames.zip", 1000, T1)).isTrue();

		assertThat(video.getStatus()).isEqualTo(VideoStatus.COMPLETED);
		assertThat(video.getFrameCount()).isEqualTo(42);
		assertThat(video.getFramesSizeBytes()).isEqualTo(1000);
		assertThat(video.isDownloadable()).isTrue();
		assertThat(video.getUpdatedAt()).isEqualTo(T1);
	}

	@Test
	void ignoresRepeatedOrLateEvents() {
		Video video = newVideo();
		video.complete(3, "frames.zip", 10, T1);

		assertThat(video.startProcessing(T1)).isFalse();
		assertThat(video.complete(5, "outro.zip", 10, T1)).isFalse();
		assertThat(video.fail("tarde demais", T1)).isFalse();
		assertThat(video.getStatus()).isEqualTo(VideoStatus.COMPLETED);
		assertThat(video.getFrameCount()).isEqualTo(3);
	}

	@Test
	void canFailFromPendingOrProcessing() {
		Video pending = newVideo();
		Video processing = newVideo();
		processing.startProcessing(T1);

		assertThat(pending.fail("arquivo corrompido", T1)).isTrue();
		assertThat(processing.fail("arquivo corrompido", T1)).isTrue();
		assertThat(processing.getFailureReason()).isEqualTo("arquivo corrompido");
		assertThat(processing.isDownloadable()).isFalse();
		assertThat(processing.getStatus().isFinal()).isTrue();
	}

	@Test
	void buildsZipFilenameFromOriginal() {
		assertThat(newVideo().framesFilename()).isEqualTo("aula.final_frames.zip");
		Video noExtension = Video.register(UUID.randomUUID(), UUID.randomUUID(), null, "video", 1, "k", T0);
		assertThat(noExtension.framesFilename()).isEqualTo("video_frames.zip");
	}

	@ParameterizedTest
	@ValueSource(strings = { "a.mp4", "B.MOV", "c.mkv", "d.avi", "e.webm", "f.flv", "g.wmv" })
	void acceptsSupportedFormats(String filename) {
		assertThat(VideoFormat.requireSupportedExtension(filename)).isNotBlank();
	}

	@ParameterizedTest
	@ValueSource(strings = { "foto.png", "documento", "script.mp4.exe" })
	void rejectsOtherFormats(String filename) {
		assertThatThrownBy(() -> VideoFormat.requireSupportedExtension(filename))
			.isInstanceOf(UnsupportedVideoFormatException.class)
			.hasMessageContaining("mp4");
	}

	@Test
	void rejectsNullFilename() {
		assertThatThrownBy(() -> VideoFormat.requireSupportedExtension(null)).isInstanceOf(
			UnsupportedVideoFormatException.class
		);
	}
}
