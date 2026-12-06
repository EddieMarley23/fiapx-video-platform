package br.com.fiapx.processor.domain;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Empacota os frames num .zip, em streaming (não carrega as imagens em memória). */
public final class ZipPackager {

	private ZipPackager() {}

	public static long zip(List<Path> files, Path target) {
		try (OutputStream out = Files.newOutputStream(target); ZipOutputStream zip = new ZipOutputStream(out)) {
			for (Path file : files) {
				zip.putNextEntry(new ZipEntry(file.getFileName().toString()));
				Files.copy(file, zip);
				zip.closeEntry();
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Falha ao gerar o arquivo .zip", e);
		}
		try {
			return Files.size(target);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
