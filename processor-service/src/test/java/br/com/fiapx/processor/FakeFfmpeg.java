package br.com.fiapx.processor;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Copia o script {@code fake-ffmpeg.sh} para um arquivo executável temporário. */
public final class FakeFfmpeg {

	private FakeFfmpeg() {}

	public static Path install() {
		try (InputStream script = FakeFfmpeg.class.getResourceAsStream("/fake-ffmpeg.sh")) {
			Path target = Files.createTempFile("fake-ffmpeg", ".sh");
			Files.copy(script, target, StandardCopyOption.REPLACE_EXISTING);
			if (!target.toFile().setExecutable(true)) {
				throw new IllegalStateException("Não foi possível tornar o script executável");
			}
			target.toFile().deleteOnExit();
			return target;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
