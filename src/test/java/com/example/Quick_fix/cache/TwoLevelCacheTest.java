package com.example.Quick_fix.cache;

import com.example.Quick_fix.cache.dto.CacheInvalidationMessage;
import com.example.Quick_fix.cache.dto.CachedValueEnvelope;
import com.example.Quick_fix.config.CaffeineConfig;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TwoLevelCacheTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    private TwoLevelCacheProperties properties;
    private CacheMetricsService metricsService;
    private Cache<Object, Object> caffeineCache;
    private TwoLevelCache twoLevelCache;

    @BeforeEach
    void setUp() {
        properties = new TwoLevelCacheProperties();
        properties.setEnabled(true);
        properties.getRedis().setEnabled(true);

        metricsService = new CacheMetricsService(new SimpleMeterRegistry());
        caffeineCache = Caffeine.newBuilder()
                .maximumSize(100)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build();

        twoLevelCache = new TwoLevelCache(
                "test-cache",
                caffeineCache,
                redisTemplate,
                properties,
                metricsService
        );
    }

    @Test
    @DisplayName("1. L1 Caffeine Cache Hit")
    void testL1CacheHit() {
        // Arrange
        String key = "key1";
        String value = "hello-l1";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        twoLevelCache.put(key, value);

        // Reset invocations after put so we only measure get() behavior
        clearInvocations(redisTemplate);

        // Act
        org.springframework.cache.Cache.ValueWrapper wrapper = twoLevelCache.get(key);

        // Assert
        assertNotNull(wrapper);
        assertEquals(value, wrapper.get());
        // Verify redis was not queried on L1 get hit
        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    @DisplayName("2. L1 Miss -> L2 Redis Hit (Populates L1)")
    void testL1MissL2Hit() {
        // Arrange
        String key = "key2";
        String value = "hello-l2";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        long currentVersion = twoLevelCache.getCurrentVersion(key);
        CachedValueEnvelope envelope = CachedValueEnvelope.of(value, currentVersion);
        when(valueOperations.get("test-cache:key2")).thenReturn(envelope);

        // Act - First request: misses L1, hits L2
        org.springframework.cache.Cache.ValueWrapper wrapper1 = twoLevelCache.get(key);

        // Assert first request
        assertNotNull(wrapper1);
        assertEquals(value, wrapper1.get());
        verify(valueOperations, times(1)).get("test-cache:key2");

        // Act - Second request: should now hit L1 directly without querying Redis
        org.springframework.cache.Cache.ValueWrapper wrapper2 = twoLevelCache.get(key);
        assertNotNull(wrapper2);
        assertEquals(value, wrapper2.get());
        // Verify Redis was NOT queried a second time
        verify(valueOperations, times(1)).get("test-cache:key2");
    }

    @Test
    @DisplayName("3. L1 Miss -> L2 Miss -> DB Fallback & Write-back")
    void testDbFallbackAndWriteBack() {
        // Arrange
        String key = "key3";
        String expectedDbValue = "db-fetched-data";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("test-cache:key3")).thenReturn(null);

        AtomicInteger dbHits = new AtomicInteger(0);
        Callable<String> dbLoader = () -> {
            dbHits.incrementAndGet();
            return expectedDbValue;
        };

        // Act
        String result = twoLevelCache.get(key, dbLoader);

        // Assert
        assertEquals(expectedDbValue, result);
        assertEquals(1, dbHits.get());
        // Verify written to Redis
        verify(valueOperations, times(1)).set(eq("test-cache:key3"), any(CachedValueEnvelope.class), anyLong(), eq(TimeUnit.SECONDS));

        // Subsequent get should hit L1 without calling dbLoader again
        String cachedResult = twoLevelCache.get(key, dbLoader);
        assertEquals(expectedDbValue, cachedResult);
        assertEquals(1, dbHits.get()); // still 1!
    }

    @Test
    @DisplayName("4. Redis Unavailable Fallback (Graceful Degradation)")
    void testRedisUnavailableFallback() {
        // Arrange
        String key = "key4";
        String expectedValue = "fallback-data";
        when(redisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("Upstash Redis unreachable"));

        AtomicInteger dbHits = new AtomicInteger(0);
        Callable<String> dbLoader = () -> {
            dbHits.incrementAndGet();
            return expectedValue;
        };

        // Act - Must not throw exception
        String result = assertDoesNotThrow(() -> twoLevelCache.get(key, dbLoader));

        // Assert
        assertEquals(expectedValue, result);
        assertEquals(1, dbHits.get());

        // L1 Caffeine was populated even though Redis was down
        org.springframework.cache.Cache.ValueWrapper wrapper = twoLevelCache.get(key);
        assertNotNull(wrapper);
        assertEquals(expectedValue, wrapper.get());
    }

    @Test
    @DisplayName("5. Cache Invalidation After Update")
    void testCacheInvalidation() {
        // Arrange
        String key = "service_123";
        String value = "AC Repair";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        twoLevelCache.put(key, value);

        // Assert before eviction
        assertNotNull(twoLevelCache.get(key));

        // Act
        twoLevelCache.evict(key);

        // Assert after eviction: L1 is empty and Redis delete called
        assertNull(caffeineCache.getIfPresent(key));
        verify(redisTemplate, times(1)).delete("test-cache:service_123");
    }

    @Test
    @DisplayName("6. Cross-Instance Invalidation via Pub/Sub Listener")
    void testCrossInstanceInvalidation() {
        // Arrange
        TwoLevelCacheManager cacheManager = mock(TwoLevelCacheManager.class);
        when(cacheManager.getTwoLevelCache("test-cache")).thenReturn(twoLevelCache);

        RedisSerializer serializer = mock(RedisSerializer.class);
        doReturn(serializer).when(redisTemplate).getValueSerializer();

        CacheMessageListener listener = new CacheMessageListener(cacheManager, properties, redisTemplate);

        String key = "cat_456";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        twoLevelCache.put(key, "Electrical");
        assertNotNull(caffeineCache.getIfPresent(key));

        CacheInvalidationMessage messageObj = CacheInvalidationMessage.builder()
                .cacheName("test-cache")
                .key(key)
                .version(twoLevelCache.getCurrentVersion(key) + 1)
                .originInstanceId("remote-instance-node-2")
                .timestamp(System.currentTimeMillis())
                .build();

        when(serializer.deserialize(any())).thenReturn(messageObj);
        DefaultMessage redisMessage = new DefaultMessage("quickfix:cache:invalidation".getBytes(), new byte[0]);

        // Act - Remote message arrives
        listener.onMessage(redisMessage, null);

        // Assert - L1 Caffeine is purged
        assertNull(caffeineCache.getIfPresent(key));
    }

    @Test
    @DisplayName("7. Stale Repopulation Prevention (Version Fencing)")
    void testStaleRepopulationPrevention() {
        // Arrange
        String key = "pricing_item";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("test-cache:pricing_item")).thenReturn(null);

        Callable<String> slowDbLoader = () -> {
            // Simulate another thread/request committing an update while this query was in-flight
            twoLevelCache.incrementVersion(key);
            return "stale-old-pricing";
        };

        // Act
        String result = twoLevelCache.get(key, slowDbLoader);

        // Assert - Returned to caller, but write-back was rejected to prevent overwriting newer DB state
        assertEquals("stale-old-pricing", result);
        assertNull(caffeineCache.getIfPresent(key));
        verify(valueOperations, never()).set(eq("test-cache:pricing_item"), any(), anyLong(), any());
    }

    @Test
    @DisplayName("8. Concurrent Single-Flight Locking (Prevents Cache Stampede)")
    void testConcurrentCachePopulation() throws InterruptedException {
        // Arrange
        String key = "concurrent_key";
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("test-cache:concurrent_key")).thenReturn(null);

        AtomicInteger dbInvocations = new AtomicInteger(0);
        Callable<String> slowLoader = () -> {
            Thread.sleep(50); // simulate 50ms DB query
            dbInvocations.incrementAndGet();
            return "shared-value";
        };

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch finishLatch = new CountDownLatch(threadCount);

        // Act - 10 threads try to get the same missing key simultaneously
        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    String val = twoLevelCache.get(key, slowLoader);
                    assertEquals("shared-value", val);
                } catch (Exception e) {
                    fail("Exception in thread: " + e.getMessage());
                } finally {
                    finishLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        assertTrue(finishLatch.await(5, TimeUnit.SECONDS));
        executor.shutdown();

        // Assert - The DB loader was invoked exactly once!
        assertEquals(1, dbInvocations.get());
    }
}
