package br.com.fiapx.video.infrastructure.cache;

import br.com.fiapx.video.application.port.VideoListCache;
import br.com.fiapx.video.application.usecase.VideoView;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Cache da listagem sobre o {@link CacheManager} (Redis em produção).
 *
 * <p>O cache é uma otimização: se o Redis falhar, a listagem vem do banco e o erro só é logado.
 * A invalidação acontece após o commit, para uma leitura concorrente não recolocar no cache um
 * estado que ainda não foi gravado.
 */
@Component
public class SpringVideoListCache implements VideoListCache {

	public static final String CACHE_NAME = "user-videos";

	private static final Logger log = LoggerFactory.getLogger(SpringVideoListCache.class);

	private final CacheManager cacheManager;

	public SpringVideoListCache(CacheManager cacheManager) {
		this.cacheManager = cacheManager;
	}

	@Override
	@SuppressWarnings("unchecked")
	public Optional<List<VideoView>> get(UUID ownerId) {
		try {
			Cache.ValueWrapper cached = cache().get(ownerId.toString());
			return cached == null ? Optional.empty() : Optional.ofNullable((List<VideoView>) cached.get());
		} catch (RuntimeException e) {
			log.warn("Cache indisponível na leitura: {}", e.getMessage());
			return Optional.empty();
		}
	}

	@Override
	public void put(UUID ownerId, List<VideoView> videos) {
		try {
			cache().put(ownerId.toString(), List.copyOf(videos));
		} catch (RuntimeException e) {
			log.warn("Cache indisponível na escrita: {}", e.getMessage());
		}
	}

	@Override
	public void evict(UUID ownerId) {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(
				new TransactionSynchronization() {
					@Override
					public void afterCommit() {
						evictNow(ownerId);
					}
				}
			);
		} else {
			evictNow(ownerId);
		}
	}

	private void evictNow(UUID ownerId) {
		try {
			cache().evict(ownerId.toString());
		} catch (RuntimeException e) {
			log.warn("Cache indisponível na invalidação: {}", e.getMessage());
		}
	}

	private Cache cache() {
		return cacheManager.getCache(CACHE_NAME);
	}
}
