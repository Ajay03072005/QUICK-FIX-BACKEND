package com.example.Quick_fix.cache.dto;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CacheInvalidationMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    private String cacheName;
    private String key; // null means clear all in cache
    private long version;
    private String originInstanceId;
    private long timestamp;
}
