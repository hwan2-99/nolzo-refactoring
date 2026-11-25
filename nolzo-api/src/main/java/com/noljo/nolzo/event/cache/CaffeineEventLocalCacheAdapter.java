package com.noljo.nolzo.event.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.noljo.nolzo.event.application.port.out.EventLocalCachePort;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CaffeineEventLocalCacheAdapter implements EventLocalCachePort {

    private static final String ALL_EVENTS_KEY = "all";

    private final Cache<Long, String> detailCache;
    private final Cache<String, String> listCache;

    public CaffeineEventLocalCacheAdapter(
            @Value("${app.event.cache.local-ttl-ms:1000}") long ttlMillis,
            @Value("${app.event.cache.local-max-size:10000}") long maximumSize
    ) {
        this.detailCache = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMillis(ttlMillis))
                .maximumSize(maximumSize)
                .build();
        this.listCache = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMillis(ttlMillis))
                .maximumSize(1)
                .build();
    }

    @Override
    public Optional<String> findById(Long eventId) {
        return Optional.ofNullable(detailCache.getIfPresent(eventId));
    }

    @Override
    public void put(Long eventId, String json) {
        detailCache.put(eventId, json);
    }

    @Override
    public Optional<String> findAll() {
        return Optional.ofNullable(listCache.getIfPresent(ALL_EVENTS_KEY));
    }

    @Override
    public void putAll(String json) {
        listCache.put(ALL_EVENTS_KEY, json);
    }

    @Override
    public void evict(Long eventId) {
        detailCache.invalidate(eventId);
    }

    @Override
    public void evictAll() {
        listCache.invalidateAll();
    }
}
