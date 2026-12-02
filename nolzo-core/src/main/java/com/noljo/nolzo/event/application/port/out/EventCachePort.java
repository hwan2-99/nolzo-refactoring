package com.noljo.nolzo.event.application.port.out;

import com.noljo.nolzo.event.dto.EventResponse;
import java.util.List;
import java.util.Optional;

public interface EventCachePort {

    Optional<EventResponse> findById(Long eventId);

    Optional<String> findByIdJson(Long eventId);

    void put(Long eventId, EventResponse event);

    Optional<List<EventResponse>> findAll();

    Optional<String> findAllJson();

    void putAll(List<EventResponse> events);

    void evict(Long eventId);

    void evictAll();
}
