package br.com.fiapx.processor.application.port;

import java.nio.file.Path;

public interface ObjectStorage {
	void download(String key, Path target);

	void upload(String key, Path source, String contentType);
}
