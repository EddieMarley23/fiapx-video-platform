package br.com.fiapx.processor.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import br.com.fiapx.processor.FakeFfmpeg;
import br.com.fiapx.processor.infrastructure.messaging.RabbitTopology;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.StatObjectArgs;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Worker de ponta a ponta com RabbitMQ e S3 reais: consome {@code video.uploaded}, processa,
 * publica o andamento e grava o .zip; mensagens que esgotam as tentativas viram FAILED via DLQ.
 */
@SpringBootTest(
	properties = {
		"spring.rabbitmq.listener.simple.retry.initial-interval=100ms",
		"spring.rabbitmq.listener.simple.retry.max-retries=1",
	}
)
@Testcontainers
class ProcessorFlowIT {

	@Container
	@ServiceConnection
	static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

	@Container
	static GenericContainer<?> s3 = new GenericContainer<>("chrislusf/seaweedfs:3.97")
		.withCopyToContainer(MountableFile.forClasspathResource("seaweedfs-s3.json"), "/etc/seaweedfs/s3.json")
		.withCommand("server", "-dir=/data", "-s3", "-s3.port=8333", "-s3.config=/etc/seaweedfs/s3.json")
		.withExposedPorts(8333)
		.waitingFor(Wait.forHttp("/").forPort(8333).forStatusCodeMatching(code -> code < 500))
		.withStartupTimeout(Duration.ofMinutes(2));

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("app.storage.endpoint", () -> "http://" + s3.getHost() + ":" + s3.getMappedPort(8333));
		registry.add("app.ffmpeg.binary", () -> FakeFfmpeg.install().toString());
	}

	@Autowired
	private RabbitTemplate rabbitTemplate;

	@Autowired
	private MinioClient s3Client;

	@Autowired
	private ObjectMapper objectMapper;

	@BeforeEach
	void createBucket() throws Exception {
		if (!s3Client.bucketExists(BucketExistsArgs.builder().bucket("fiapx-videos").build())) {
			s3Client.makeBucket(MakeBucketArgs.builder().bucket("fiapx-videos").build());
		}
		while (rabbitTemplate.receive(RabbitTopology.STATUS_QUEUE) != null) {
			// descarta eventos de testes anteriores
		}
	}

	@Test
	void processesValidVideoAndStoresZip() throws Exception {
		UUID videoId = UUID.randomUUID();
		String key = "videos/u/" + videoId + "/source.mp4";
		putObject(key, "video-ok");

		publishUploaded(videoId, key);

		List<JsonNode> events = awaitStatusEvents(2);
		assertThat(events).extracting(e -> e.get("status").asText()).containsExactly("PROCESSING", "COMPLETED");
		JsonNode completed = events.get(1);
		assertThat(completed.get("frameCount").asInt()).isEqualTo(3);
		assertThat(completed.get("ownerEmail").asText()).isEqualTo("it@fiapx.com");
		String framesKey = completed.get("framesKey").asText();
		long size = s3Client.statObject(StatObjectArgs.builder().bucket("fiapx-videos").object(framesKey).build()).size();
		assertThat(size).isEqualTo(completed.get("framesSizeBytes").asLong());
	}

	@Test
	void corruptedVideoFailsImmediately() throws Exception {
		UUID videoId = UUID.randomUUID();
		String key = "videos/u/" + videoId + "/source.mp4";
		putObject(key, "corrompido");

		publishUploaded(videoId, key);

		List<JsonNode> events = awaitStatusEvents(2);
		assertThat(events.get(1).get("status").asText()).isEqualTo("FAILED");
		assertThat(events.get(1).get("failureReason").asText()).contains("Invalid data");
	}

	@Test
	void missingSourceGoesToDeadLetterAndIsReportedAsFailed() throws Exception {
		UUID videoId = UUID.randomUUID();

		publishUploaded(videoId, "videos/u/" + videoId + "/nao-existe.mp4");

		// PROCESSING (uma vez por tentativa, mesmo eventId) e, após a DLQ, FAILED.
		await()
			.atMost(Duration.ofSeconds(30))
			.until(() -> {
				Message m = rabbitTemplate.receive(RabbitTopology.STATUS_QUEUE);
				return m != null && objectMapper.readTree(m.getBody()).get("status").asText().equals("FAILED");
			});
	}

	private List<JsonNode> awaitStatusEvents(int count) {
		List<JsonNode> events = new ArrayList<>();
		await()
			.atMost(Duration.ofSeconds(30))
			.until(() -> {
				Message m = rabbitTemplate.receive(RabbitTopology.STATUS_QUEUE);
				if (m != null) {
					events.add(objectMapper.readTree(new String(m.getBody(), StandardCharsets.UTF_8)));
				}
				return events.size() >= count;
			});
		return events;
	}

	private void putObject(String key, String content) throws Exception {
		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		s3Client.putObject(
			PutObjectArgs.builder().bucket("fiapx-videos").object(key).stream(new ByteArrayInputStream(bytes), bytes.length, -1).build()
		);
	}

	private void publishUploaded(UUID videoId, String key) {
		String json =
			"{\"eventId\":\"%s\",\"videoId\":\"%s\",\"ownerId\":\"%s\",\"ownerEmail\":\"it@fiapx.com\",\"ownerName\":\"IT\",\"originalFilename\":\"aula.mp4\",\"storageKey\":\"%s\",\"occurredAt\":\"%s\"}".formatted(
				UUID.randomUUID(),
				videoId,
				UUID.randomUUID(),
				key,
				Instant.now()
			);
		Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
			.setContentType(MessageProperties.CONTENT_TYPE_JSON)
			.build();
		rabbitTemplate.send(RabbitTopology.EVENTS_EXCHANGE, RabbitTopology.VIDEO_UPLOADED, message);
	}
}
