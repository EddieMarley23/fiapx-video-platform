package br.com.fiapx.video.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fiapx.video.application.port.AuthenticatedUser;
import br.com.fiapx.video.application.usecase.UploadVideosUseCase;
import br.com.fiapx.video.application.usecase.VideoQueryUseCase;
import br.com.fiapx.video.application.usecase.VideoView;
import br.com.fiapx.video.config.SecurityConfig;
import br.com.fiapx.video.domain.exception.InvalidUploadException;
import br.com.fiapx.video.domain.exception.UnsupportedVideoFormatException;
import br.com.fiapx.video.domain.exception.VideoNotFoundException;
import br.com.fiapx.video.domain.exception.VideoNotReadyException;
import br.com.fiapx.video.domain.video.VideoStatus;
import br.com.fiapx.video.infrastructure.security.JwtAuthenticationFilter;
import br.com.fiapx.video.infrastructure.security.JwtProperties;
import br.com.fiapx.video.infrastructure.security.TokenVerifier;
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(VideoController.class)
@Import({ SecurityConfig.class, JwtAuthenticationFilter.class, TokenVerifier.class })
@EnableConfigurationProperties(JwtProperties.class)
@TestPropertySource(properties = { "security.jwt.secret=test-secret", "security.jwt.issuer=fiapx-auth" })
class VideoControllerTest {

	private static final UUID USER_ID = UUID.randomUUID();

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private UploadVideosUseCase uploadVideos;

	@MockitoBean
	private VideoQueryUseCase videoQuery;

	static String token(String secret, Instant expiresAt) {
		return JWT.create()
			.withIssuer("fiapx-auth")
			.withSubject(USER_ID.toString())
			.withClaim("email", "ana@fiapx.com")
			.withClaim("name", "Ana")
			.withExpiresAt(expiresAt)
			.sign(Algorithm.HMAC256(secret));
	}

	static String bearer() {
		return "Bearer " + token("test-secret", Instant.now().plusSeconds(600));
	}

	static VideoView view(VideoStatus status) {
		return new VideoView(UUID.randomUUID(), "aula.mp4", 100, status, 10, 50L, null, Instant.now(), Instant.now());
	}

	@Test
	void requiresValidToken() throws Exception {
		mockMvc.perform(get("/api/videos")).andExpect(status().isUnauthorized());
		mockMvc
			.perform(get("/api/videos").header("Authorization", "Bearer " + token("outro-segredo", Instant.now().plusSeconds(60))))
			.andExpect(status().isUnauthorized());
		mockMvc
			.perform(get("/api/videos").header("Authorization", "Bearer " + token("test-secret", Instant.now().minusSeconds(60))))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/videos").header("Authorization", "Bearer lixo")).andExpect(status().isUnauthorized());
	}

	@Test
	void uploadAcceptsMultipleFiles() throws Exception {
		when(uploadVideos.upload(any(AuthenticatedUser.class), any())).thenReturn(
			List.of(view(VideoStatus.PENDING), view(VideoStatus.PENDING))
		);

		mockMvc
			.perform(
				multipart("/api/videos")
					.file(new MockMultipartFile("files", "a.mp4", "video/mp4", new byte[] { 1 }))
					.file(new MockMultipartFile("files", "b.mp4", "video/mp4", new byte[] { 2 }))
					.header("Authorization", bearer())
			)
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].status").value("PENDING"))
			.andExpect(jsonPath("$[0].downloadUrl").doesNotExist());
	}

	@Test
	void uploadErrorsBecome400() throws Exception {
		when(uploadVideos.upload(any(), any())).thenThrow(new UnsupportedVideoFormatException("foto.png"));
		mockMvc
			.perform(
				multipart("/api/videos")
					.file(new MockMultipartFile("files", "foto.png", "image/png", new byte[] { 1 }))
					.header("Authorization", bearer())
			)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("foto.png")));

		org.mockito.Mockito.doThrow(new InvalidUploadException("vazio")).when(uploadVideos).upload(any(), any());
		mockMvc
			.perform(
				multipart("/api/videos")
					.file(new MockMultipartFile("files", "a.mp4", "video/mp4", new byte[] { 1 }))
					.header("Authorization", bearer())
			)
			.andExpect(status().isBadRequest());

		mockMvc.perform(multipart("/api/videos").header("Authorization", bearer())).andExpect(status().isBadRequest());
	}

	@Test
	void listsVideosWithDownloadLinkWhenCompleted() throws Exception {
		VideoView done = view(VideoStatus.COMPLETED);
		when(videoQuery.listByOwner(USER_ID)).thenReturn(List.of(done, view(VideoStatus.PROCESSING)));

		mockMvc
			.perform(get("/api/videos").header("Authorization", bearer()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].downloadUrl").value("/api/videos/" + done.id() + "/download"))
			.andExpect(jsonPath("$[0].frameCount").value(10))
			.andExpect(jsonPath("$[1].downloadUrl").doesNotExist());
	}

	@Test
	void getsSingleVideoOr404() throws Exception {
		VideoView video = view(VideoStatus.PENDING);
		when(videoQuery.get(USER_ID, video.id())).thenReturn(video);
		UUID missing = UUID.randomUUID();
		when(videoQuery.get(USER_ID, missing)).thenThrow(new VideoNotFoundException(missing));

		mockMvc
			.perform(get("/api/videos/" + video.id()).header("Authorization", bearer()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.filename").value("aula.mp4"));
		mockMvc.perform(get("/api/videos/" + missing).header("Authorization", bearer())).andExpect(status().isNotFound());
	}

	@Test
	void downloadsZip() throws Exception {
		UUID id = UUID.randomUUID();
		when(videoQuery.downloadFrames(USER_ID, id)).thenReturn(
			new VideoQueryUseCase.FramesDownload("aula_frames.zip", 3L, new ByteArrayInputStream(new byte[] { 'z', 'i', 'p' }))
		);

		mockMvc
			.perform(get("/api/videos/" + id + "/download").header("Authorization", bearer()))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "application/zip"))
			.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("aula_frames.zip")))
			.andExpect(content().bytes(new byte[] { 'z', 'i', 'p' }));
	}

	@Test
	void downloadOfUnfinishedVideoIs409AndUnexpectedErrorsAre503() throws Exception {
		UUID pending = UUID.randomUUID();
		UUID broken = UUID.randomUUID();
		when(videoQuery.downloadFrames(USER_ID, pending)).thenThrow(new VideoNotReadyException(pending, VideoStatus.PENDING));
		when(videoQuery.downloadFrames(eq(USER_ID), eq(broken))).thenThrow(new IllegalStateException("storage fora"));

		mockMvc.perform(get("/api/videos/" + pending + "/download").header("Authorization", bearer())).andExpect(status().isConflict());
		mockMvc
			.perform(get("/api/videos/" + broken + "/download").header("Authorization", bearer()))
			.andExpect(status().isServiceUnavailable());
	}

	@Test
	void staticUiIsPublic() throws Exception {
		mockMvc.perform(get("/index.html")).andExpect(status().isOk());
		mockMvc.perform(get("/qualquer-coisa")).andExpect(status().isUnauthorized());
	}
}
