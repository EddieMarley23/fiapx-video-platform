package br.com.fiapx.video.infrastructure.storage;

import io.minio.MinioClient;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

@Configuration
public class StorageConfig {

	/** O SDK do MinIO é um cliente S3 genérico; funciona com qualquer storage compatível. */
	@Bean
	public MinioClient s3Client(StorageProperties properties) {
		return MinioClient.builder()
			.endpoint(properties.endpoint())
			.region(properties.region())
			.credentials(properties.accessKey(), properties.secretKey())
			.build();
	}

	@EventListener(ApplicationReadyEvent.class)
	public void createBucket(ApplicationReadyEvent event) {
		event.getApplicationContext().getBean(S3VideoStorage.class).ensureBucket();
	}
}
