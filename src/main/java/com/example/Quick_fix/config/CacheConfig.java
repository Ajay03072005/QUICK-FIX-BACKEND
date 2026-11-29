package com.example.Quick_fix.config;

import com.example.Quick_fix.cache.CacheMessageListener;
import com.example.Quick_fix.cache.CacheMetricsService;
import com.example.Quick_fix.cache.TwoLevelCacheManager;
import com.example.Quick_fix.cache.TwoLevelCacheProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
@EnableCaching
public class CacheConfig {

    private final CaffeineConfig caffeineConfig;
    private final RedisTemplate<String, Object> redisTemplate;
    private final TwoLevelCacheProperties properties;
    private final CacheMetricsService metricsService;

    @Autowired(required = false)
    private RedisMessageListenerContainer redisMessageListenerContainer;

    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private CacheMessageListener cacheMessageListener;

    @Autowired(required = false)
    private ChannelTopic invalidationTopic;

    public CacheConfig(
            CaffeineConfig caffeineConfig,
            @Autowired(required = false) RedisTemplate<String, Object> redisTemplate,
            TwoLevelCacheProperties properties,
            CacheMetricsService metricsService) {
        this.caffeineConfig = caffeineConfig;
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.metricsService = metricsService;
    }

    @Bean
    @ConditionalOnMissingBean(MeterRegistry.class)
    public static MeterRegistry meterRegistry() {
        return new SimpleMeterRegistry();
    }

    @Bean
    @Primary
    public TwoLevelCacheManager cacheManager() {
        return new TwoLevelCacheManager(caffeineConfig, redisTemplate, properties, metricsService);
    }

    @PostConstruct
    public void setupMessageListener() {
        if (properties.getRedis().isEnabled()
                && redisMessageListenerContainer != null
                && cacheMessageListener != null
                && invalidationTopic != null) {
            redisMessageListenerContainer.addMessageListener(cacheMessageListener, invalidationTopic);
        }
    }
}
