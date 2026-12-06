package br.com.fiapx.video.domain.video;

import br.com.fiapx.video.domain.exception.UnsupportedVideoFormatException;
import java.util.Locale;
import java.util.Set;

/** Formatos aceitos (os mesmos do projeto base). */
public final class VideoFormat {

	public static final Set<String> SUPPORTED_EXTENSIONS = Set.of("mp4", "avi", "mov", "mkv", "wmv", "flv", "webm");

	private VideoFormat() {}

	/** Retorna a extensão em minúsculas, ou lança se o arquivo não for um vídeo suportado. */
	public static String requireSupportedExtension(String filename) {
		String extension = extensionOf(filename);
		if (!SUPPORTED_EXTENSIONS.contains(extension)) {
			throw new UnsupportedVideoFormatException(filename);
		}
		return extension;
	}

	static String extensionOf(String filename) {
		if (filename == null) {
			return "";
		}
		int dot = filename.lastIndexOf('.');
		return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
	}
}
