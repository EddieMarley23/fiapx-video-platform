package br.com.fiapx.processor.infrastructure.ffmpeg;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param binary  caminho do executável do ffmpeg
 * @param fps     frames extraídos por segundo de vídeo (o projeto base usa 1)
 * @param timeout tempo máximo de processamento de um vídeo
 */
@ConfigurationProperties(prefix = "app.ffmpeg")
public record FfmpegProperties(String binary, double fps, Duration timeout) {}
