package com.example.Quick_fix.cache;

import com.example.Quick_fix.config.CaffeineConfig;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;

public class TwoLevelCacheManager implements CacheManager {

    private final ConcurrentMap<String, TwoLevelCache> cacheMap = new ConcurrentHashMap<>();
    private final CaffeineConfig caffeineConfig;
    private final RedisTemplate<String, Object> redisTemplate;
    private final TwoLevelCacheProperties properties;
    private final CacheMetricsService metricsService;

    public TwoLevelCacheManager(
            CaffeineConfig caffeineConfig,
            RedisTemplate<String, Object> redisTemplate,
            TwoLevelCacheProperties properties,
            CacheMetricsService metricsService) {
        this.caffeineConfig = caffeineConfig;
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.metricsService = metricsService;
    }

    @Override
    public Cache getCache(String name) {
        return this.cacheMap.computeIfAbsent(name, this::createCache);
    }

    private TwoLevelCache createCache(String name) {
        var caffeine = caffeineConfig.buildCaffeineCache(name);
        return new TwoLevelCache(name, caffeine, redisTemplate, properties, metricsService);
    }

    @Override
    public Collection<String> getCacheNames() {
        return Collections.unmodifiableSet(this.cacheMap.keySet());
    }

    public TwoLevelCache getTwoLevelCache(String name) {
        return (TwoLevelCache) getCache(name);
    }
}
