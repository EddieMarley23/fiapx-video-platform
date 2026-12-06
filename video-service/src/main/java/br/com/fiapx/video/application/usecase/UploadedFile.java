package br.com.fiapx.video.application.usecase;

import java.io.IOException;
import java.io.InputStream;

/** Arquivo recebido no upload, independente do framework web. */
public record UploadedFile(String filename, String contentType, long size, ContentSource content) {
	@FunctionalInterface
	public interface ContentSource {
		InputStream open() throws IOException;
	}
}
