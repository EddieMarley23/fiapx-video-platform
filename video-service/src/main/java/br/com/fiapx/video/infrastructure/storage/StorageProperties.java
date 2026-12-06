package br.com.fiapx.video.infrastructure.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Object storage S3-compatível: SeaweedFS/MinIO localmente, Amazon S3 em nuvem. */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String endpoint, String region, String accessKey, String secretKey, String bucket) {}
