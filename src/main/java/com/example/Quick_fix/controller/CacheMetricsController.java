package com.example.Quick_fix.controller;

import com.example.Quick_fix.cache.CacheInvalidationService;
import com.example.Quick_fix.cache.CacheMetricsService;
import com.example.Quick_fix.cache.TwoLevelCacheManager;
import java.util.Collection;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/cache")
public class CacheMetricsController {

    private final CacheMetricsService metricsService;
    private final CacheInvalidationService invalidationService;
    private final TwoLevelCacheManager cacheManager;

    public CacheMetricsController(
            CacheMetricsService metricsService,
            CacheInvalidationService invalidationService,
            TwoLevelCacheManager cacheManager) {
        this.metricsService = metricsService;
        this.invalidationService = invalidationService;
        this.cacheManager = cacheManager;
    }

    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> getMetrics() {
        return ResponseEntity.ok(metricsService.getMetricsSnapshot());
    }

    @GetMapping("/names")
    public ResponseEntity<Collection<String>> getCacheNames() {
        return ResponseEntity.ok(cacheManager.getCacheNames());
    }

    @PostMapping("/clear")
    public ResponseEntity<Map<String, String>> clearCache(@RequestParam(required = false) String cacheName) {
        if (cacheName != null && !cacheName.isBlank()) {
            invalidationService.clear(cacheName);
            return ResponseEntity.ok(Map.of("message", "Cache '" + cacheName + "' cleared successfully."));
        } else {
            for (String name : cacheManager.getCacheNames()) {
                invalidationService.clear(name);
            }
            return ResponseEntity.ok(Map.of("message", "All caches cleared successfully."));
        }
    }
}
