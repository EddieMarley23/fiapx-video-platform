package br.com.fiapx.video.infrastructure.cache;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

@Configuration
@EnableCaching
public class CacheConfig {

	/** TTL curto: mesmo que uma invalidação se perca, a listagem se corrige sozinha. */
	@Bean
	public RedisCacheManagerBuilderCustomizer videoListCacheTtl(@Value("${app.cache.video-list-ttl:60s}") Duration ttl) {
		return builder ->
			builder.withCacheConfiguration(
				SpringVideoListCache.CACHE_NAME,
				RedisCacheConfiguration.defaultCacheConfig().entryTtl(ttl).disableCachingNullValues()
			);
	}
}
