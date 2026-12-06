package br.com.fiapx.notification.infrastructure.idempotency;

import br.com.fiapx.notification.application.port.ProcessedEventStore;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Registro de eventos notificados no Redis, com expiração: compartilhado entre as réplicas do
 * serviço e sem crescer para sempre.
 */
@Component
public class RedisProcessedEventStore implements ProcessedEventStore {

	private static final String PREFIX = "notification:processed:";

	private final StringRedisTemplate redis;
	private final Duration retention;

	public RedisProcessedEventStore(StringRedisTemplate redis, @Value("${app.notification.dedup-retention:7d}") Duration retention) {
		this.redis = redis;
		this.retention = retention;
	}

	@Override
	public boolean alreadyProcessed(UUID eventId) {
		return Boolean.TRUE.equals(redis.hasKey(PREFIX + eventId));
	}

	@Override
	public void markProcessed(UUID eventId) {
		redis.opsForValue().set(PREFIX + eventId, "1", retention);
	}
}
