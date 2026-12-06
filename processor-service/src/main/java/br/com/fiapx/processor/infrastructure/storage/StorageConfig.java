package br.com.fiapx.processor.infrastructure.storage;

import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StorageConfig {

	@Bean
	public MinioClient s3Client(StorageProperties properties) {
		return MinioClient.builder()
			.endpoint(properties.endpoint())
			.region(properties.region())
			.credentials(properties.accessKey(), properties.secretKey())
			.build();
	}
}
