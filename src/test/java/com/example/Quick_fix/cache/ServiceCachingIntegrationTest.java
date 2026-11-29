package com.example.Quick_fix.cache;

import com.example.Quick_fix.Entity.ServiceEntity;
import com.example.Quick_fix.ResponseModel.ServiceResponseModel;
import com.example.Quick_fix.repository.ServiceRepository;
import com.example.Quick_fix.service.ServiceCatalogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ServiceCachingIntegrationTest {

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    private TwoLevelCacheManager cacheManager;
    private CacheInvalidationService invalidationService;
    private ServiceCatalogService serviceCatalogService;

    @BeforeEach
    void setUp() {
        TwoLevelCacheProperties properties = new TwoLevelCacheProperties();
        properties.setEnabled(true);
        properties.getRedis().setEnabled(true);

        com.example.Quick_fix.config.CaffeineConfig caffeineConfig = new com.example.Quick_fix.config.CaffeineConfig(properties);
        CacheMetricsService metricsService = new CacheMetricsService(new io.micrometer.core.instrument.simple.SimpleMeterRegistry());

        cacheManager = new TwoLevelCacheManager(caffeineConfig, redisTemplate, properties, metricsService);
        invalidationService = new CacheInvalidationService(
                cacheManager,
                redisTemplate,
                new org.springframework.data.redis.listener.ChannelTopic("quickfix:cache:invalidation"),
                properties
        );
        serviceCatalogService = new ServiceCatalogService(serviceRepository, invalidationService);
    }

    @Test
    @DisplayName("Service Catalog Cache: L1 Hit and Invalidation")
    void testServiceCatalogCaching() {
        // Arrange
        ServiceEntity s1 = new ServiceEntity();
        s1.setId(1);
        s1.setUniqueId("SRV-101");
        s1.setServiceType("ELECTRICAL");
        s1.setActive(true);
        s1.setServiceCharge(500.0);

        when(serviceRepository.findByUniqueId("SRV-101")).thenReturn(Optional.of(s1));
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        TwoLevelCache cache = cacheManager.getTwoLevelCache("services");

        // Act 1: Cold request (loads through loader into cache)
        ServiceResponseModel res1 = cache.get("SRV-101", () -> serviceCatalogService.getServiceByUniqueId("SRV-101"));
        assertNotNull(res1);
        assertEquals("SRV-101", res1.getUniqueId());
        verify(serviceRepository, times(1)).findByUniqueId("SRV-101");

        // Act 2: Warm request (served directly from L1 Caffeine)
        ServiceResponseModel res2 = cache.get("SRV-101", () -> serviceCatalogService.getServiceByUniqueId("SRV-101"));
        assertNotNull(res2);
        assertEquals("SRV-101", res2.getUniqueId());
        // Repository should still have been called only once!
        verify(serviceRepository, times(1)).findByUniqueId("SRV-101");

        // Act 3: Invalidation
        serviceCatalogService.evictService("SRV-101");
        com.github.benmanes.caffeine.cache.Cache<Object, Object> nativeCache =
                (com.github.benmanes.caffeine.cache.Cache<Object, Object>) cache.getNativeCache();
        assertNull(nativeCache.getIfPresent("SRV-101"));
        verify(redisTemplate, atLeastOnce()).delete("services:SRV-101");
    }
}
