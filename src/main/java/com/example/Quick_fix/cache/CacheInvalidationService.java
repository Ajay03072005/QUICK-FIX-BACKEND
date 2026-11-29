package com.example.Quick_fix.cache;

import com.example.Quick_fix.cache.dto.CacheInvalidationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class CacheInvalidationService {

    private static final Logger log = LoggerFactory.getLogger(CacheInvalidationService.class);

    private final TwoLevelCacheManager cacheManager;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ChannelTopic invalidationTopic;
    private final TwoLevelCacheProperties properties;

    public CacheInvalidationService(
            @org.springframework.context.annotation.Lazy TwoLevelCacheManager cacheManager,
            RedisTemplate<String, Object> redisTemplate,
            ChannelTopic invalidationTopic,
            TwoLevelCacheProperties properties) {
        this.cacheManager = cacheManager;
        this.redisTemplate = redisTemplate;
        this.invalidationTopic = invalidationTopic;
        this.properties = properties;
    }

    /**
     * Invalidate a single key across all instances after the active DB transaction commits.
     */
    public void evict(String cacheName, Object key) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executeEvict(cacheName, key);
                }
            });
        } else {
            executeEvict(cacheName, key);
        }
    }

    /**
     * Clear all keys in a cache across all instances after the active DB transaction commits.
     */
    public void clear(String cacheName) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executeClear(cacheName);
                }
            });
        } else {
            executeClear(cacheName);
        }
    }

    private void executeEvict(String cacheName, Object key) {
        TwoLevelCache cache = cacheManager.getTwoLevelCache(cacheName);
        long newVersion = cache.incrementVersion(key);
        cache.evict(key);

        publishInvalidation(cacheName, String.valueOf(key), newVersion);
    }

    private void executeClear(String cacheName) {
        TwoLevelCache cache = cacheManager.getTwoLevelCache(cacheName);
        long newVersion = cache.incrementVersion("*");
        cache.clear();

        publishInvalidation(cacheName, null, newVersion);
    }

    private void publishInvalidation(String cacheName, String key, long version) {
        if (properties.getRedis().isEnabled() && redisTemplate != null) {
            try {
                CacheInvalidationMessage message = CacheInvalidationMessage.builder()
                        .cacheName(cacheName)
                        .key(key)
                        .version(version)
                        .originInstanceId(properties.getInstanceId())
                        .timestamp(System.currentTimeMillis())
                        .build();

                redisTemplate.convertAndSend(invalidationTopic.getTopic(), message);
                log.debug("Published cache invalidation message for cache='{}', key='{}', version={}", cacheName, key, version);
            } catch (Exception e) {
                log.warn("Failed to publish cache invalidation message for cache='{}', key='{}': {}", cacheName, key, e.getMessage());
            }
        }
    }
}
