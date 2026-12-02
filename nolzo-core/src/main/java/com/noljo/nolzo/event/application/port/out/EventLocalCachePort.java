package com.noljo.nolzo.event.application.port.out;

import java.util.Optional;

public interface EventLocalCachePort {

    Optional<String> findById(Long eventId);

    void put(Long eventId, String json);

    Optional<String> findAll();

    void putAll(String json);

    void evict(Long eventId);

    void evictAll();
}
