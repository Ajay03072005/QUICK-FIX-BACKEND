package com.example.Quick_fix.config;

import com.example.Quick_fix.cache.TwoLevelCacheProperties;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfig {

    private final TwoLevelCacheProperties cacheProperties;

    @Value("${REDIS_URL:}")
    private String redisUrl;

    @Value("${REDIS_HOST:localhost}")
    private String redisHost;

    @Value("${REDIS_PORT:6379}")
    private int redisPort;

    @Value("${REDIS_PASSWORD:}")
    private String redisPassword;

    @Value("${REDIS_SSL:false}")
    private boolean redisSsl;

    public RedisConfig(TwoLevelCacheProperties cacheProperties) {
        this.cacheProperties = cacheProperties;
    }

    /** Define our own factory so REDIS_URL can accept Upstash's redis-cli form. */
    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
        String rawUrl = redisUrl == null ? "" : redisUrl.trim();
        if (!rawUrl.isEmpty()) {
            String url = rawUrl;
            int uriStart = url.indexOf("redis://");
            int secureUriStart = url.indexOf("rediss://");
            if (uriStart >= 0) url = url.substring(uriStart);
            else if (secureUriStart >= 0) url = url.substring(secureUriStart);

            try {
                java.net.URI uri = java.net.URI.create(url);
                String host = uri.getHost();
                if (host == null) throw new IllegalArgumentException("URL must include a host");
                int port = uri.getPort() > 0 ? uri.getPort() : 6379;
                RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host, port);
                if (uri.getUserInfo() != null) {
                    String[] credentials = uri.getUserInfo().split(":", 2);
                    config.setPassword(RedisPassword.of(credentials.length == 2 ? credentials[1] : credentials[0]));
                }
                boolean tls = url.startsWith("rediss://") || rawUrl.contains("--tls")
                        || host.endsWith(".upstash.io") || redisSsl;
                if (tls) {
                    return new LettuceConnectionFactory(config,
                            LettuceClientConfiguration.builder().useSsl().build());
                }
                return new LettuceConnectionFactory(config);
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("Invalid REDIS_URL. Set it to a Redis URL or a redis-cli command containing one.", ex);
            }
        }

        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(redisHost, redisPort);
        if (redisPassword != null && !redisPassword.isBlank()) {
            config.setPassword(RedisPassword.of(redisPassword));
        }
        if (redisSsl || redisHost.endsWith(".upstash.io")) {
            return new LettuceConnectionFactory(config, LettuceClientConfiguration.builder().useSsl().build());
        }
        return new LettuceConnectionFactory(config);
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.activateDefaultTyping(
                LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY
        );

        GenericJackson2JsonRedisSerializer jsonSerializer = new GenericJackson2JsonRedisSerializer(objectMapper);
        StringRedisSerializer stringSerializer = new StringRedisSerializer();

        template.setKeySerializer(stringSerializer);
        template.setValueSerializer(jsonSerializer);
        template.setHashKeySerializer(stringSerializer);
        template.setHashValueSerializer(jsonSerializer);
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public ChannelTopic invalidationTopic() {
        return new ChannelTopic(cacheProperties.getInvalidationTopic());
    }

    @Bean
    @ConditionalOnProperty(name = "app.cache.redis.enabled", havingValue = "true", matchIfMissing = true)
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        return container;
    }
}
