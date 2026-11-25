package com.noljo.nolzo.event.service;

import com.noljo.nolzo.event.application.port.out.EventCachePort;
import com.noljo.nolzo.event.dto.EventResponse;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EventCachedQueryService {

    private final EventCachePort eventCachePort;
    private final EventDatabaseQueryService databaseQueryService;
    private final Object allEventsLock = new Object();
    private final ConcurrentHashMap<Long, Object> eventLocks = new ConcurrentHashMap<>();

    public EventResponse findById(Long eventId) {
        return eventCachePort.findById(eventId)
                .orElseGet(() -> loadAndCacheEvent(eventId));
    }

    public List<EventResponse> findAll() {
        return eventCachePort.findAll()
                .orElseGet(this::loadAndCacheAllEvents);
    }

    public void evict(Long eventId) {
        eventCachePort.evict(eventId);
        eventCachePort.evictAll();
    }

    public void evictAll() {
        eventCachePort.evictAll();
    }

    private EventResponse loadAndCacheEvent(Long eventId) {
        Object lock = eventLocks.computeIfAbsent(eventId, ignored -> new Object());
        try {
            synchronized (lock) {
                return eventCachePort.findById(eventId)
                        .orElseGet(() -> {
                            EventResponse event = databaseQueryService.findById(eventId);
                            eventCachePort.put(eventId, event);
                            return event;
                        });
            }
        } finally {
            eventLocks.remove(eventId, lock);
        }
    }

    private List<EventResponse> loadAndCacheAllEvents() {
        synchronized (allEventsLock) {
            return eventCachePort.findAll()
                    .orElseGet(() -> {
                        List<EventResponse> events = databaseQueryService.findAll();
                        eventCachePort.putAll(events);
                        return events;
                    });
        }
    }
}
