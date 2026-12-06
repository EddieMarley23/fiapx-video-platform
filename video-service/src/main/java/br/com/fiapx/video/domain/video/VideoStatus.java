package br.com.fiapx.video.domain.video;

/**
 * Ciclo de vida de um vídeo.
 *
 * <pre>
 * PENDING ──▶ PROCESSING ──▶ COMPLETED
 *    │             │
 *    └─────────────┴───────▶ FAILED
 * </pre>
 *
 * COMPLETED e FAILED são finais.
 */
public enum VideoStatus {
	PENDING,
	PROCESSING,
	COMPLETED,
	FAILED;

	public boolean isFinal() {
		return this == COMPLETED || this == FAILED;
	}
}
