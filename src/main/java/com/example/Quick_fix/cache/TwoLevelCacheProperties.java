package com.example.Quick_fix.cache;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app.cache")
public class TwoLevelCacheProperties {

    private boolean enabled = true;
    private RedisProperties redis = new RedisProperties();
    private String invalidationTopic = "quickfix:cache:invalidation";
    private String instanceId = UUID.randomUUID().toString().substring(0, 8);
    private long defaultL1TtlSeconds = 300;
    private long defaultL2TtlSeconds = 1800;
    private long defaultL1MaxSize = 200;
    private Map<String, CacheSpec> specs = new HashMap<>();

    @Data
    public static class RedisProperties {
        private boolean enabled = true;
    }

    @Data
    public static class CacheSpec {
        private long l1TtlSeconds = 300;
        private long l2TtlSeconds = 1800;
        private long l1MaxSize = 200;
    }

    public CacheSpec getSpecForCache(String cacheName) {
        if (specs != null && specs.containsKey(cacheName)) {
            return specs.get(cacheName);
        }
        CacheSpec defaultSpec = new CacheSpec();
        defaultSpec.setL1TtlSeconds(defaultL1TtlSeconds);
        defaultSpec.setL2TtlSeconds(defaultL2TtlSeconds);
        defaultSpec.setL1MaxSize(defaultL1MaxSize);
        return defaultSpec;
    }
}
