package com.example.Quick_fix.cache;

import com.example.Quick_fix.ResponseModel.ServiceResponseModel;
import com.example.Quick_fix.cache.dto.CachedValueEnvelope;
import com.example.Quick_fix.config.CaffeineConfig;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CacheBenchmarkTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    @Test
    @DisplayName("Benchmark Cold vs L2 vs Warm L1 Latency")
    void benchmarkCacheLatencies() {
        TwoLevelCacheProperties properties = new TwoLevelCacheProperties();
        properties.setEnabled(true);
        properties.getRedis().setEnabled(true);

        CacheMetricsService metricsService = new CacheMetricsService(new SimpleMeterRegistry());
        var caffeine = Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(5, TimeUnit.MINUTES)
                .recordStats()
                .build();

        TwoLevelCache cache = new TwoLevelCache("services", caffeine, redisTemplate, properties, metricsService);

        ServiceResponseModel model = new ServiceResponseModel();
        model.setId(101);
        model.setUniqueId("SRV-ELEC-01");
        model.setServiceType("ELECTRICAL");
        model.setServiceCharge(450.0);
        model.setActive(true);

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // Simulated TiDB loader with 35ms query latency
        Callable<ServiceResponseModel> dbLoader = () -> {
            Thread.sleep(35);
            return model;
        };

        // 1. Cold DB Request
        long t0 = System.nanoTime();
        ServiceResponseModel coldResult = cache.get("SRV-ELEC-01", dbLoader);
        long coldDurationNanos = System.nanoTime() - t0;
        double coldMs = coldDurationNanos / 1_000_000.0;
        assertNotNull(coldResult);

        // 2. Warm L1 Caffeine Request (in-memory)
        long t1 = System.nanoTime();
        ServiceResponseModel l1Result = cache.get("SRV-ELEC-01", dbLoader);
        long l1DurationNanos = System.nanoTime() - t1;
        double l1Ms = l1DurationNanos / 1_000_000.0;
        assertNotNull(l1Result);

        // 3. Clear L1 to test L2 Redis Hit (simulated 2.5ms Upstash / network round-trip)
        cache.evictLocal("SRV-ELEC-01");
        CachedValueEnvelope envelope = CachedValueEnvelope.of(model, cache.getCurrentVersion("SRV-ELEC-01"));
        when(valueOperations.get(eq("services:SRV-ELEC-01"))).thenAnswer(invocation -> {
            Thread.sleep(2); // simulate 2ms Redis round-trip
            return envelope;
        });

        long t2 = System.nanoTime();
        ServiceResponseModel l2Result = cache.get("SRV-ELEC-01", dbLoader);
        long l2DurationNanos = System.nanoTime() - t2;
        double l2Ms = l2DurationNanos / 1_000_000.0;
        assertNotNull(l2Result);

        System.out.println("=================================================");
        System.out.println("   QUICK-FIX TWO-LEVEL CACHING BENCHMARK REPORT  ");
        System.out.println("=================================================");
        System.out.printf("1. Cold Request (TiDB DB Fallback) : %8.3f ms%n", coldMs);
        System.out.printf("2. L2 Distributed Hit (Redis)      : %8.3f ms%n", l2Ms);
        System.out.printf("3. Warm Local Hit (L1 Caffeine)    : %8.3f ms (%d ns)%n", l1Ms, l1DurationNanos);
        System.out.printf("4. Speedup (Cold vs Warm L1)       : %8.1fx faster%n", coldMs / Math.max(l1Ms, 0.001));
        System.out.println("=================================================");
    }
}
