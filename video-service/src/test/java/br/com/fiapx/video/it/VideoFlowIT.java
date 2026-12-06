package br.com.fiapx.video.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fiapx.video.infrastructure.messaging.RabbitTopology;
import br.com.fiapx.video.infrastructure.persistence.OutboxMessageJpaRepository;
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Fluxo completo do video-service com a infraestrutura real: upload → outbox → RabbitMQ →
 * (processador simulado) → eventos de status → listagem via cache Redis → download do S3.
 */
@SpringBootTest(properties = { "security.jwt.secret=it-secret", "app.outbox.poll-interval-ms=200" })
@AutoConfigureMockMvc
@Testcontainers
class VideoFlowIT {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

	@Container
	@ServiceConnection
	static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

	@Container
	@ServiceConnection(name = "redis")
	static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

	/** Object storage S3-compatível (o mesmo usado no docker compose). */
	@Container
	static GenericContainer<?> s3 = new GenericContainer<>("chrislusf/seaweedfs:3.97")
		.withCopyToContainer(MountableFile.forClasspathResource("seaweedfs-s3.json"), "/etc/seaweedfs/s3.json")
		.withCommand("server", "-dir=/data", "-s3", "-s3.port=8333", "-s3.config=/etc/seaweedfs/s3.json")
		.withExposedPorts(8333)
		.waitingFor(Wait.forHttp("/").forPort(8333).forStatusCodeMatching(code -> code < 500))
		.withStartupTimeout(Duration.ofMinutes(2));

	@DynamicPropertySource
	static void storage(DynamicPropertyRegistry registry) {
		registry.add("app.storage.endpoint", () -> "http://" + s3.getHost() + ":" + s3.getMappedPort(8333));
		registry.add("app.storage.access-key", () -> "fiapx");
		registry.add("app.storage.secret-key", () -> "fiapx-secret");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RabbitTemplate rabbitTemplate;

	@Autowired
	private MinioClient minioClient;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private OutboxMessageJpaRepository outboxRepository;

	private final UUID userId = UUID.randomUUID();

	private String bearer() {
		return (
			"Bearer " +
			JWT.create()
				.withIssuer("fiapx-auth")
				.withSubject(userId.toString())
				.withClaim("email", "it@fiapx.com")
				.withClaim("name", "IT")
				.withExpiresAt(Instant.now().plusSeconds(600))
				.sign(Algorithm.HMAC256("it-secret"))
		);
	}

	@Test
	void uploadIsEnqueuedAndStatusFlowsUntilDownload() throws Exception {
		String response = mockMvc
			.perform(
				multipart("/api/videos")
					.file(new MockMultipartFile("files", "aula.mp4", "video/mp4", "conteudo-do-video".getBytes()))
					.header("Authorization", bearer())
			)
			.andExpect(status().isAccepted())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String videoId = objectMapper.readTree(response).get(0).get("id").asText();

		// O relay do outbox publica o evento na fila do processador.
		Message uploaded = await()
			.atMost(Duration.ofSeconds(15))
			.until(() -> rabbitTemplate.receive(RabbitTopology.PROCESSOR_QUEUE), m -> m != null);
		JsonNode event = objectMapper.readTree(new String(uploaded.getBody(), StandardCharsets.UTF_8));
		assertThat(event.get("videoId").asText()).isEqualTo(videoId);
		assertThat(event.get("ownerEmail").asText()).isEqualTo("it@fiapx.com");
		assertThat(event.get("storageKey").asText()).endsWith("/source.mp4");
		await().atMost(Duration.ofSeconds(5)).until(() -> outboxRepository.countByPublishedAtIsNull() == 0);

		// Primeira listagem: PENDING (e fica no cache).
		mockMvc
			.perform(get("/api/videos").header("Authorization", bearer()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].status").value("PENDING"));

		// Processador simulado: grava o zip e publica o andamento.
		byte[] zip = "PK-zip".getBytes();
		String framesKey = "frames/" + userId + "/" + videoId + "/frames.zip";
		minioClient.putObject(
			PutObjectArgs.builder()
				.bucket("fiapx-videos")
				.object(framesKey)
				.stream(new ByteArrayInputStream(zip), zip.length, -1)
				.build()
		);
		publishStatus(RabbitTopology.PROCESSING_STARTED, videoId, "PROCESSING", "");
		publishStatus(
			RabbitTopology.PROCESSING_COMPLETED,
			videoId,
			"COMPLETED",
			",\"frameCount\":5,\"framesKey\":\"" + framesKey + "\",\"framesSizeBytes\":" + zip.length
		);

		await()
			.atMost(Duration.ofSeconds(15))
			.untilAsserted(() ->
				mockMvc
					.perform(get("/api/videos").header("Authorization", bearer()))
					.andExpect(jsonPath("$[0].status").value("COMPLETED"))
					.andExpect(jsonPath("$[0].frameCount").value(5))
			);

		mockMvc
			.perform(get("/api/videos/" + videoId + "/download").header("Authorization", bearer()))
			.andExpect(status().isOk())
			.andExpect(content().bytes(zip));

		mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());
	}

	private void publishStatus(String routingKey, String videoId, String status, String extraFields) {
		String json =
			"{\"eventId\":\"" +
			UUID.randomUUID() +
			"\",\"videoId\":\"" +
			videoId +
			"\",\"status\":\"" +
			status +
			"\",\"occurredAt\":\"" +
			Instant.now() +
			"\"" +
			extraFields +
			"}";
		Message message = MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8))
			.setContentType(MessageProperties.CONTENT_TYPE_JSON)
			.build();
		rabbitTemplate.send(RabbitTopology.EVENTS_EXCHANGE, routingKey, message);
	}
}
