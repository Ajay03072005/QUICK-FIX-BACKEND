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
public class CachedValueEnvelope implements Serializable {
    private static final long serialVersionUID = 1L;

    private Object payload;
    private long version;
    private long createdAt;
    private boolean nullValue;

    public static CachedValueEnvelope of(Object payload, long version) {
        return CachedValueEnvelope.builder()
                .payload(payload)
                .version(version)
                .createdAt(System.currentTimeMillis())
                .nullValue(payload == null)
                .build();
    }
}
