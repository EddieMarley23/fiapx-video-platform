package br.com.fiapx.notification.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import br.com.fiapx.notification.infrastructure.messaging.RabbitTopology;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** RabbitMQ, Redis e um SMTP real (Mailpit): o e-mail chega uma única vez, mesmo com reentrega. */
@SpringBootTest
@Testcontainers
class NotificationFlowIT {

	@Container
	@ServiceConnection
	static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

	@Container
	@ServiceConnection(name = "redis")
	static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

	@Container
	static GenericContainer<?> mailpit = new GenericContainer<>("axllent/mailpit:v1.27").withExposedPorts(1025, 8025);

	@DynamicPropertySource
	static void smtp(DynamicPropertyRegistry registry) {
		registry.add("spring.mail.host", mailpit::getHost);
		registry.add("spring.mail.port", () -> mailpit.getMappedPort(1025));
	}

	@Autowired
	private RabbitTemplate rabbitTemplate;

	@Autowired
	private ObjectMapper objectMapper;

	private final HttpClient http = HttpClient.newHttpClient();

	@Test
	void failedProcessingSendsOneEmailEvenWhenRedelivered() throws Exception {
		String json =
			"{\"eventId\":\"%s\",\"videoId\":\"%s\",\"status\":\"FAILED\",\"failureReason\":\"Arquivo corrompido\",\"ownerEmail\":\"ana@fiapx.com\",\"ownerName\":\"Ana\",\"originalFilename\":\"aula.mp4\"}".formatted(
				UUID.randomUUID(),
				UUID.randomUUID()
			);
		for (int i = 0; i < 2; i++) {
			rabbitTemplate.send(
				RabbitTopology.EVENTS_EXCHANGE,
				RabbitTopology.PROCESSING_FAILED,
				MessageBuilder.withBody(json.getBytes(StandardCharsets.UTF_8)).setContentType(MessageProperties.CONTENT_TYPE_JSON).build()
			);
		}

		await().atMost(Duration.ofSeconds(20)).until(() -> messages().get("messages_count").asInt() >= 1);
		await().pollDelay(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() -> true);

		JsonNode inbox = messages();
		assertThat(inbox.get("messages_count").asInt()).isEqualTo(1);
		JsonNode email = inbox.get("messages").get(0);
		assertThat(email.get("To").get(0).get("Address").asText()).isEqualTo("ana@fiapx.com");
		assertThat(email.get("Subject").asText()).contains("Falha").contains("aula.mp4");
	}

	private JsonNode messages() throws Exception {
		HttpResponse<String> response = http.send(
			HttpRequest.newBuilder(
				URI.create("http://" + mailpit.getHost() + ":" + mailpit.getMappedPort(8025) + "/api/v1/messages")
			).build(),
			HttpResponse.BodyHandlers.ofString()
		);
		return objectMapper.readTree(response.body());
	}
}
