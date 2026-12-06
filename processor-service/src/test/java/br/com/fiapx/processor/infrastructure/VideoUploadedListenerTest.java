package br.com.fiapx.processor.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.fiapx.processor.application.event.VideoUploadedEvent;
import br.com.fiapx.processor.application.usecase.ProcessVideoUseCase;
import br.com.fiapx.processor.infrastructure.messaging.VideoUploadedListener;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

class VideoUploadedListenerTest {

	private final ProcessVideoUseCase useCase = mock(ProcessVideoUseCase.class);
	private final VideoUploadedListener listener = new VideoUploadedListener(useCase, JsonMapper.builder().build());
	private final UUID videoId = UUID.randomUUID();
	private final Message message = new Message(
		("{\"eventId\":\"" +
			UUID.randomUUID() +
			"\",\"videoId\":\"" +
			videoId +
			"\",\"ownerId\":\"" +
			UUID.randomUUID() +
			"\",\"ownerEmail\":\"a@b.com\",\"originalFilename\":\"a.mp4\",\"storageKey\":\"k.mp4\"," +
			"\"occurredAt\":\"2026-01-01T10:00:00Z\",\"campoNovo\":\"ignorado\"}").getBytes(),
		new MessageProperties()
	);

	@Test
	void deserializesAndProcesses() {
		listener.onVideoUploaded(message);

		ArgumentCaptor<VideoUploadedEvent> captor = ArgumentCaptor.forClass(VideoUploadedEvent.class);
		verify(useCase).process(captor.capture());
		assertThat(captor.getValue().videoId()).isEqualTo(videoId);
		assertThat(captor.getValue().storageKey()).isEqualTo("k.mp4");
	}

	@Test
	void deadLettersAreReportedAsFailures() {
		listener.onDeadLetter(message);

		verify(useCase).failAfterRetries(org.mockito.ArgumentMatchers.argThat(e -> e.videoId().equals(videoId)));
	}
}
