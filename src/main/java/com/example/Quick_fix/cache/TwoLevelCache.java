package com.example.Quick_fix.cache;

import com.example.Quick_fix.cache.dto.CachedValueEnvelope;
import com.github.benmanes.caffeine.cache.Cache;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.support.AbstractValueAdaptingCache;
import org.springframework.data.redis.core.RedisTemplate;

public class TwoLevelCache extends AbstractValueAdaptingCache {

    private static final Logger log = LoggerFactory.getLogger(TwoLevelCache.class);

    private final String name;
    private final Cache<Object, Object> caffeineCache;
    private final RedisTemplate<String, Object> redisTemplate;
    private final TwoLevelCacheProperties properties;
    private final CacheMetricsService metricsService;
    private final TwoLevelCacheProperties.CacheSpec spec;

    private final Map<Object, Object> keyLocks = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> keyVersions = new ConcurrentHashMap<>();

    public TwoLevelCache(
            String name,
            Cache<Object, Object> caffeineCache,
            RedisTemplate<String, Object> redisTemplate,
            TwoLevelCacheProperties properties,
            CacheMetricsService metricsService) {
        super(true); // allow null values
        this.name = name;
        this.caffeineCache = caffeineCache;
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.metricsService = metricsService;
        this.spec = properties.getSpecForCache(name);
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public Object getNativeCache() {
        return this.caffeineCache;
    }

    private String getRedisKey(Object key) {
        return this.name + ":" + Objects.toString(key);
    }

    public long getCurrentVersion(Object key) {
        String k = Objects.toString(key);
        return keyVersions.computeIfAbsent(k, v -> new AtomicLong(System.currentTimeMillis())).get();
    }

    public long incrementVersion(Object key) {
        String k = Objects.toString(key);
        return keyVersions.computeIfAbsent(k, v -> new AtomicLong(System.currentTimeMillis())).incrementAndGet();
    }

    @Override
    protected Object lookup(Object key) {
        if (!properties.isEnabled()) {
            return null;
        }

        // 1. Check Caffeine L1
        Object l1Val = caffeineCache.getIfPresent(key);
        if (l1Val != null) {
            metricsService.recordL1Hit(name);
            if (l1Val instanceof CachedValueEnvelope envelope) {
                if (envelope.isNullValue()) {
                    return null;
                }
                return envelope.getPayload();
            }
            return l1Val;
        }
        metricsService.recordL1Miss(name);

        // 2. Check Redis L2 (if enabled)
        if (properties.getRedis().isEnabled() && redisTemplate != null) {
            String redisKey = getRedisKey(key);
            try {
                Object l2Val = redisTemplate.opsForValue().get(redisKey);
                if (l2Val != null) {
                    metricsService.recordL2Hit(name);
                    CachedValueEnvelope envelope;
                    if (l2Val instanceof CachedValueEnvelope env) {
                        envelope = env;
                    } else {
                        envelope = CachedValueEnvelope.of(l2Val, getCurrentVersion(key));
                    }

                    // Check version fencing: if envelope version < current known key version, reject stale
                    if (envelope.getVersion() < getCurrentVersion(key)) {
                        metricsService.recordStaleRejection(name);
                        evictFromRedis(redisKey);
                        return null;
                    }

                    // Populate L1 Caffeine
                    caffeineCache.put(key, envelope);

                    return envelope.isNullValue() ? null : envelope.getPayload();
                } else {
                    metricsService.recordL2Miss(name);
                }
            } catch (Exception e) {
                metricsService.recordRedisFailure(name);
                log.warn("Redis read failure for key '{}' in cache '{}'. Falling back to DB. Error: {}", redisKey, name, e.getMessage());
            }
        }

        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        if (!properties.isEnabled()) {
            try {
                return valueLoader.call();
            } catch (Exception e) {
                throw new ValueRetrievalException(key, valueLoader, e);
            }
        }

        // Fast path: lookup L1 / L2
        Object existing = lookup(key);
        if (existing != null) {
            return (T) existing;
        }

        // Prevent cache stampede with per-key single-flight lock
        Object lock = keyLocks.computeIfAbsent(key, k -> new Object());
        synchronized (lock) {
            try {
                // Double check inside lock
                existing = lookup(key);
                if (existing != null) {
                    return (T) existing;
                }

                // TiDB fallback
                metricsService.recordDbFallback(name);
                long startDb = System.nanoTime();
                long startVersion = getCurrentVersion(key);

                T loadedValue;
                try {
                    loadedValue = valueLoader.call();
                } catch (Exception e) {
                    throw new ValueRetrievalException(key, valueLoader, e);
                } finally {
                    metricsService.recordDbQueryTime(name, System.nanoTime() - startDb);
                }

                // Check version fencing before repopulating
                if (getCurrentVersion(key) == startVersion) {
                    put(key, loadedValue);
                } else {
                    metricsService.recordStaleRejection(name);
                    log.info("Discarded concurrent stale write back for cache '{}', key '{}'", name, key);
                }

                return loadedValue;
            } finally {
                keyLocks.remove(key);
            }
        }
    }

    @Override
    public void put(Object key, Object value) {
        if (!properties.isEnabled()) {
            return;
        }

        long version = getCurrentVersion(key);
        CachedValueEnvelope envelope = CachedValueEnvelope.of(value, version);

        // Put in L1
        caffeineCache.put(key, envelope);

        // Put in L2 Redis
        if (properties.getRedis().isEnabled() && redisTemplate != null) {
            String redisKey = getRedisKey(key);
            try {
                redisTemplate.opsForValue().set(redisKey, envelope, spec.getL2TtlSeconds(), TimeUnit.SECONDS);
            } catch (Exception e) {
                metricsService.recordRedisFailure(name);
                log.warn("Redis write failure for key '{}' in cache '{}'. Error: {}", redisKey, name, e.getMessage());
            }
        }
    }

    @Override
    public void evict(Object key) {
        incrementVersion(key);
        evictLocal(key);

        if (properties.getRedis().isEnabled() && redisTemplate != null) {
            String redisKey = getRedisKey(key);
            evictFromRedis(redisKey);
        }
        metricsService.recordEviction(name);
    }

    public void evictLocal(Object key) {
        caffeineCache.invalidate(key);
    }

    private void evictFromRedis(String redisKey) {
        try {
            redisTemplate.delete(redisKey);
        } catch (Exception e) {
            metricsService.recordRedisFailure(name);
            log.warn("Redis evict failure for key '{}' in cache '{}'. Error: {}", redisKey, name, e.getMessage());
        }
    }

    @Override
    public void clear() {
        clearLocal();

        if (properties.getRedis().isEnabled() && redisTemplate != null) {
            try {
                Set<String> keys = redisTemplate.keys(name + ":*");
                if (keys != null && !keys.isEmpty()) {
                    redisTemplate.delete(keys);
                }
            } catch (Exception e) {
                metricsService.recordRedisFailure(name);
                log.warn("Redis clear failure for cache '{}'. Error: {}", name, e.getMessage());
            }
        }
        metricsService.recordEviction(name);
    }

    public void clearLocal() {
        caffeineCache.invalidateAll();
    }
}
