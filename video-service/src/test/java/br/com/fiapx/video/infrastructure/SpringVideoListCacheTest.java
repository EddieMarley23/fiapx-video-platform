package br.com.fiapx.video.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fiapx.video.application.usecase.VideoView;
import br.com.fiapx.video.domain.video.VideoStatus;
import br.com.fiapx.video.infrastructure.cache.SpringVideoListCache;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class SpringVideoListCacheTest {

	private final UUID owner = UUID.randomUUID();
	private final List<VideoView> videos = List.of(
		new VideoView(UUID.randomUUID(), "a.mp4", 1, VideoStatus.PENDING, null, null, null, Instant.now(), Instant.now())
	);

	@Test
	void storesReadsAndEvicts() {
		SpringVideoListCache cache = new SpringVideoListCache(new ConcurrentMapCacheManager(SpringVideoListCache.CACHE_NAME));

		assertThat(cache.get(owner)).isEmpty();
		cache.put(owner, videos);
		assertThat(cache.get(owner)).contains(videos);
		cache.evict(owner);
		assertThat(cache.get(owner)).isEmpty();
	}

	@Test
	void evictsOnlyAfterCommitWhenInsideTransaction() {
		SpringVideoListCache cache = new SpringVideoListCache(new ConcurrentMapCacheManager(SpringVideoListCache.CACHE_NAME));
		cache.put(owner, videos);

		TransactionSynchronizationManager.initSynchronization();
		try {
			cache.evict(owner);
			assertThat(cache.get(owner)).isPresent();
			TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
			assertThat(cache.get(owner)).isEmpty();
		} finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void cacheFailuresDoNotBreakTheFlow() {
		Cache broken = mock(Cache.class);
		when(broken.get(anyString())).thenThrow(new IllegalStateException("redis fora"));
		doThrow(new IllegalStateException("redis fora")).when(broken).put(anyString(), org.mockito.ArgumentMatchers.any());
		doThrow(new IllegalStateException("redis fora")).when(broken).evict(anyString());
		CacheManager manager = mock(CacheManager.class);
		when(manager.getCache(SpringVideoListCache.CACHE_NAME)).thenReturn(broken);
		SpringVideoListCache cache = new SpringVideoListCache(manager);

		assertThat(cache.get(owner)).isEmpty();
		cache.put(owner, videos);
		cache.evict(owner);
	}
}
