package br.com.fiapx.processor.application.port;

import java.nio.file.Path;
import java.util.List;

public interface FrameExtractor {
	/**
	 * Extrai os frames do vídeo para {@code outputDir}.
	 *
	 * @throws br.com.fiapx.processor.domain.InvalidVideoException se o vídeo não puder ser lido
	 */
	List<Path> extract(Path video, Path outputDir);
}
