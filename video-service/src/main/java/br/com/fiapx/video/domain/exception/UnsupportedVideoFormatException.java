package br.com.fiapx.video.domain.exception;

import br.com.fiapx.video.domain.video.VideoFormat;
import java.util.TreeSet;

public class UnsupportedVideoFormatException extends RuntimeException {

	public UnsupportedVideoFormatException(String filename) {
		super(
			"Formato de arquivo não suportado: '" +
				filename +
				"'. Use: " +
				String.join(", ", new TreeSet<>(VideoFormat.SUPPORTED_EXTENSIONS))
		);
	}
}
