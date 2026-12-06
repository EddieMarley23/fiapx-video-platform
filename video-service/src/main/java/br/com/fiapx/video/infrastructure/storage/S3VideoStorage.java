package br.com.fiapx.video.infrastructure.storage;

import br.com.fiapx.video.application.port.VideoStorage;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.InputStream;
import org.springframework.stereotype.Component;

/**
 * Object storage S3-compatível (SeaweedFS local; em nuvem, o mesmo código aponta para o S3).
 * Arquivos grandes ficam fora do banco e acessíveis a qualquer réplica dos serviços.
 */
@Component
public class S3VideoStorage implements VideoStorage {

	/** Partes de 10 MB no upload multipart. */
	private static final long PART_SIZE = 10L * 1024 * 1024;

	private final MinioClient client;
	private final String bucket;

	public S3VideoStorage(MinioClient client, StorageProperties properties) {
		this.client = client;
		this.bucket = properties.bucket();
	}

	public void ensureBucket() {
		try {
			if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
				client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
			}
		} catch (Exception e) {
			throw new StorageException("Não foi possível preparar o bucket " + bucket, e);
		}
	}

	@Override
	public void store(String key, InputStream content, long size, String contentType) {
		try {
			client.putObject(
				PutObjectArgs.builder()
					.bucket(bucket)
					.object(key)
					.stream(content, size, PART_SIZE)
					.contentType(contentType == null ? "application/octet-stream" : contentType)
					.build()
			);
		} catch (Exception e) {
			throw new StorageException("Falha ao gravar " + key, e);
		}
	}

	@Override
	public InputStream open(String key) {
		try {
			return client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build());
		} catch (Exception e) {
			throw new StorageException("Falha ao ler " + key, e);
		}
	}

	public static class StorageException extends RuntimeException {

		public StorageException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
