package com.example.Quick_fix.cache;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

@Service
public class CacheMetricsService {

    private final MeterRegistry meterRegistry;

    private final Map<String, Counter> l1HitCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> l1MissCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> l2HitCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> l2MissCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> dbFallbackCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> redisFailureCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> evictionCounters = new ConcurrentHashMap<>();
    private final Map<String, Counter> staleRejectionCounters = new ConcurrentHashMap<>();

    private final Map<String, Timer> loadTimers = new ConcurrentHashMap<>();
    private final Map<String, Timer> dbTimers = new ConcurrentHashMap<>();

    // Internal atomic counters for quick snapshot display without needing external prometheus scraper
    private final Map<String, AtomicLong> rawCounters = new ConcurrentHashMap<>();

    public CacheMetricsService(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    private void increment(String counterType, String cacheName, Map<String, Counter> registryMap) {
        registryMap.computeIfAbsent(cacheName, k ->
                Counter.builder("quickfix.cache." + counterType)
                        .tag("cache", cacheName)
                        .description("Cache " + counterType + " count")
                        .register(meterRegistry)
        ).increment();

        rawCounters.computeIfAbsent(cacheName + "." + counterType, k -> new AtomicLong(0)).incrementAndGet();
    }

    public void recordL1Hit(String cacheName) {
        increment("l1.hit", cacheName, l1HitCounters);
    }

    public void recordL1Miss(String cacheName) {
        increment("l1.miss", cacheName, l1MissCounters);
    }

    public void recordL2Hit(String cacheName) {
        increment("l2.hit", cacheName, l2HitCounters);
    }

    public void recordL2Miss(String cacheName) {
        increment("l2.miss", cacheName, l2MissCounters);
    }

    public void recordDbFallback(String cacheName) {
        increment("db.fallback", cacheName, dbFallbackCounters);
    }

    public void recordRedisFailure(String cacheName) {
        increment("redis.failure", cacheName, redisFailureCounters);
    }

    public void recordEviction(String cacheName) {
        increment("eviction", cacheName, evictionCounters);
    }

    public void recordStaleRejection(String cacheName) {
        increment("stale.rejection", cacheName, staleRejectionCounters);
    }

    public void recordLoadTime(String cacheName, long durationNanos) {
        loadTimers.computeIfAbsent(cacheName, k ->
                Timer.builder("quickfix.cache.load.duration")
                        .tag("cache", cacheName)
                        .description("Duration to load value into cache")
                        .register(meterRegistry)
        ).record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordDbQueryTime(String cacheName, long durationNanos) {
        dbTimers.computeIfAbsent(cacheName, k ->
                Timer.builder("quickfix.cache.db.duration")
                        .tag("cache", cacheName)
                        .description("Duration of database query during cache fallback")
                        .register(meterRegistry)
        ).record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public Map<String, Object> getMetricsSnapshot() {
        Map<String, Object> snapshot = new HashMap<>();
        Map<String, Long> metrics = new HashMap<>();
        rawCounters.forEach((k, v) -> metrics.put(k, v.get()));
        snapshot.put("counters", metrics);
        snapshot.put("timestamp", System.currentTimeMillis());
        return snapshot;
    }
}
