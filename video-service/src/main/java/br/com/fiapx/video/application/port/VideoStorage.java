package br.com.fiapx.video.application.port;

import java.io.InputStream;

/** Armazenamento de objetos (MinIO/S3): vídeos enviados e os .zip gerados. */
public interface VideoStorage {
	void store(String key, InputStream content, long size, String contentType);

	InputStream open(String key);
}
