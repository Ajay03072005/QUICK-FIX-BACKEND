package com.example.Quick_fix.config;

import com.example.Quick_fix.cache.TwoLevelCacheProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CaffeineConfig {

    private final TwoLevelCacheProperties properties;

    public CaffeineConfig(TwoLevelCacheProperties properties) {
        this.properties = properties;
    }

    public Cache<Object, Object> buildCaffeineCache(String cacheName) {
        TwoLevelCacheProperties.CacheSpec spec = properties.getSpecForCache(cacheName);
        return Caffeine.newBuilder()
                .maximumSize(spec.getL1MaxSize())
                .expireAfterWrite(spec.getL1TtlSeconds(), TimeUnit.SECONDS)
                .recordStats()
                .build();
    }
}
