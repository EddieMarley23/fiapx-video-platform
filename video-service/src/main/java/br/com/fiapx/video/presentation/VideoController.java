package br.com.fiapx.video.presentation;

import br.com.fiapx.video.application.port.AuthenticatedUser;
import br.com.fiapx.video.application.usecase.UploadVideosUseCase;
import br.com.fiapx.video.application.usecase.UploadedFile;
import br.com.fiapx.video.application.usecase.VideoQueryUseCase;
import br.com.fiapx.video.presentation.dto.VideoResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/videos")
@Tag(name = "Vídeos")
@SecurityRequirement(name = "bearerAuth")
public class VideoController {

	private final UploadVideosUseCase uploadVideos;
	private final VideoQueryUseCase videoQuery;

	public VideoController(UploadVideosUseCase uploadVideos, VideoQueryUseCase videoQuery) {
		this.uploadVideos = uploadVideos;
		this.videoQuery = videoQuery;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Operation(summary = "Envia um ou mais vídeos para processamento (campo 'files')")
	public List<VideoResponse> upload(
		@AuthenticationPrincipal AuthenticatedUser user,
		@RequestPart("files") List<MultipartFile> files
	) {
		List<UploadedFile> uploaded = files
			.stream()
			.map(file -> new UploadedFile(file.getOriginalFilename(), file.getContentType(), file.getSize(), file::getInputStream))
			.toList();
		return uploadVideos.upload(user, uploaded).stream().map(VideoResponse::from).toList();
	}

	@GetMapping
	@Operation(summary = "Lista os vídeos do usuário e o status de cada um")
	public List<VideoResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
		return videoQuery.listByOwner(user.id()).stream().map(VideoResponse::from).toList();
	}

	@GetMapping("/{id}")
	@Operation(summary = "Consulta um vídeo")
	public VideoResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
		return VideoResponse.from(videoQuery.get(user.id(), id));
	}

	@GetMapping("/{id}/download")
	@Operation(summary = "Baixa o .zip com os frames extraídos")
	public ResponseEntity<InputStreamResource> download(
		@AuthenticationPrincipal AuthenticatedUser user,
		@PathVariable UUID id
	) {
		VideoQueryUseCase.FramesDownload download = videoQuery.downloadFrames(user.id(), id);
		ResponseEntity.BodyBuilder response = ResponseEntity.ok()
			.contentType(MediaType.parseMediaType("application/zip"))
			.header(
				HttpHeaders.CONTENT_DISPOSITION,
				ContentDisposition.attachment().filename(download.filename()).build().toString()
			);
		if (download.sizeBytes() != null && download.sizeBytes() > 0) {
			response.contentLength(download.sizeBytes());
		}
		return response.body(new InputStreamResource(download.content()));
	}
}
