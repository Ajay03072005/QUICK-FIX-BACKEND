package com.example.Quick_fix.cache;

import com.example.Quick_fix.cache.dto.CacheInvalidationMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class CacheMessageListener implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(CacheMessageListener.class);

    private final TwoLevelCacheManager cacheManager;
    private final TwoLevelCacheProperties properties;
    private final RedisTemplate<String, Object> redisTemplate;

    public CacheMessageListener(
            @org.springframework.context.annotation.Lazy TwoLevelCacheManager cacheManager,
            TwoLevelCacheProperties properties,
            RedisTemplate<String, Object> redisTemplate) {
        this.cacheManager = cacheManager;
        this.properties = properties;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            Object deserialized = redisTemplate.getValueSerializer().deserialize(message.getBody());
            if (deserialized instanceof CacheInvalidationMessage msg) {
                // Ignore messages sent by this instance
                if (properties.getInstanceId().equals(msg.getOriginInstanceId())) {
                    return;
                }

                log.info("Received cross-instance cache invalidation for cache='{}', key='{}', origin='{}'",
                        msg.getCacheName(), msg.getKey(), msg.getOriginInstanceId());

                TwoLevelCache cache = cacheManager.getTwoLevelCache(msg.getCacheName());
                if (cache != null) {
                    if (msg.getKey() == null) {
                        cache.clearLocal();
                    } else {
                        cache.evictLocal(msg.getKey());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to process cache invalidation message: {}", e.getMessage());
        }
    }
}
