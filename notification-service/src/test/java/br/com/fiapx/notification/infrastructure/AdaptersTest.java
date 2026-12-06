package br.com.fiapx.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fiapx.notification.application.port.EmailSender.EmailMessage;
import br.com.fiapx.notification.application.usecase.NotifyProcessingResultUseCase;
import br.com.fiapx.notification.infrastructure.email.SmtpEmailSender;
import br.com.fiapx.notification.infrastructure.idempotency.RedisProcessedEventStore;
import br.com.fiapx.notification.infrastructure.messaging.ProcessingResultListener;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.json.JsonMapper;

class AdaptersTest {

	@Test
	void smtpSenderBuildsPlainTextMessage() {
		JavaMailSender mailSender = mock(JavaMailSender.class);

		new SmtpEmailSender(mailSender, "FIAP X <no-reply@fiapx.local>").send(new EmailMessage("a@b.com", "Assunto", "Corpo"));

		verify(mailSender).send(
			argThat((SimpleMailMessage m) ->
				m.getTo()[0].equals("a@b.com") && m.getSubject().equals("Assunto") && m.getFrom().contains("no-reply")
			)
		);
	}

	@Test
	@SuppressWarnings("unchecked")
	void redisStoreUsesPrefixedKeysWithExpiration() {
		StringRedisTemplate redis = mock(StringRedisTemplate.class);
		ValueOperations<String, String> values = mock(ValueOperations.class);
		when(redis.opsForValue()).thenReturn(values);
		UUID id = UUID.randomUUID();
		when(redis.hasKey("notification:processed:" + id)).thenReturn(true);
		RedisProcessedEventStore store = new RedisProcessedEventStore(redis, Duration.ofDays(7));

		assertThat(store.alreadyProcessed(id)).isTrue();
		assertThat(store.alreadyProcessed(UUID.randomUUID())).isFalse();
		store.markProcessed(id);

		verify(values).set("notification:processed:" + id, "1", Duration.ofDays(7));
	}

	@Test
	void listenerDeserializesEvent() {
		NotifyProcessingResultUseCase useCase = mock(NotifyProcessingResultUseCase.class);
		ProcessingResultListener listener = new ProcessingResultListener(useCase, JsonMapper.builder().build());
		String json =
			"{\"eventId\":\"" + UUID.randomUUID() + "\",\"videoId\":\"" + UUID.randomUUID() + "\",\"status\":\"FAILED\",\"ownerEmail\":\"a@b.com\",\"failureReason\":\"x\"}";

		listener.onResult(new Message(json.getBytes(), new MessageProperties()));

		verify(useCase).handle(argThat(e -> e.ownerEmail().equals("a@b.com") && e.failureReason().equals("x")));
	}
}
