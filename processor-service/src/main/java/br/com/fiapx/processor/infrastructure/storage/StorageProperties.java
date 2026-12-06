package br.com.fiapx.processor.infrastructure.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String endpoint, String region, String accessKey, String secretKey, String bucket) {}
