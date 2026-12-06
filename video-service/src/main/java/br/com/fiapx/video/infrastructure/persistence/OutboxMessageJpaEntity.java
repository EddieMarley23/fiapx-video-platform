package br.com.fiapx.video.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_messages")
public class OutboxMessageJpaEntity {

	@Id
	private UUID id;

	@Column(nullable = false)
	private String exchange;

	@Column(name = "routing_key", nullable = false)
	private String routingKey;

	@Column(name = "message_type", nullable = false)
	private String messageType;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String payload;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	protected OutboxMessageJpaEntity() {}

	public OutboxMessageJpaEntity(
		UUID id,
		String exchange,
		String routingKey,
		String messageType,
		String payload,
		Instant createdAt
	) {
		this.id = id;
		this.exchange = exchange;
		this.routingKey = routingKey;
		this.messageType = messageType;
		this.payload = payload;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public String getExchange() {
		return exchange;
	}

	public String getRoutingKey() {
		return routingKey;
	}

	public String getMessageType() {
		return messageType;
	}

	public String getPayload() {
		return payload;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}

	public void markPublished(Instant when) {
		this.publishedAt = when;
	}
}
