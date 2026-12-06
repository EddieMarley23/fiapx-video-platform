package br.com.fiapx.processor.infrastructure.storage;

import br.com.fiapx.processor.application.port.ObjectStorage;
import io.minio.DownloadObjectArgs;
import io.minio.MinioClient;
import io.minio.UploadObjectArgs;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.stereotype.Component;

/** Object storage S3-compatível (SeaweedFS local, Amazon S3 em nuvem). */
@Component
public class S3ObjectStorage implements ObjectStorage {

	private final MinioClient client;
	private final String bucket;

	public S3ObjectStorage(MinioClient client, StorageProperties properties) {
		this.client = client;
		this.bucket = properties.bucket();
	}

	@Override
	public void download(String key, Path target) {
		try {
			Files.deleteIfExists(target);
			client.downloadObject(DownloadObjectArgs.builder().bucket(bucket).object(key).filename(target.toString()).build());
		} catch (Exception e) {
			throw new StorageException("Falha ao baixar " + key, e);
		}
	}

	@Override
	public void upload(String key, Path source, String contentType) {
		try {
			client.uploadObject(
				UploadObjectArgs.builder().bucket(bucket).object(key).filename(source.toString()).contentType(contentType).build()
			);
		} catch (Exception e) {
			throw new StorageException("Falha ao enviar " + key, e);
		}
	}

	public static class StorageException extends RuntimeException {

		public StorageException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
