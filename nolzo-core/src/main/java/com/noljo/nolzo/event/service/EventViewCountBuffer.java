package com.noljo.nolzo.event.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import org.springframework.stereotype.Component;

@Component
public class EventViewCountBuffer {

    private final ReentrantReadWriteLock bufferLock = new ReentrantReadWriteLock();
    private ConcurrentHashMap<Long, LongAdder> activeBuffer = new ConcurrentHashMap<>();

    public void increment(Long eventId) {
        bufferLock.readLock().lock();
        try {
            activeBuffer.computeIfAbsent(eventId, ignored -> new LongAdder()).increment();
        } finally {
            bufferLock.readLock().unlock();
        }
    }

    public Map<Long, Long> drain() {
        ConcurrentHashMap<Long, LongAdder> drained;
        bufferLock.writeLock().lock();
        try {
            drained = activeBuffer;
            activeBuffer = new ConcurrentHashMap<>();
        } finally {
            bufferLock.writeLock().unlock();
        }
        if (drained.isEmpty()) {
            return Map.of();
        }

        Map<Long, Long> result = new LinkedHashMap<>();
        drained.forEach((eventId, count) -> result.put(eventId, count.sum()));
        return result;
    }

    public void restore(Map<Long, Long> viewCounts) {
        bufferLock.readLock().lock();
        try {
            viewCounts.forEach((eventId, count) ->
                    activeBuffer.computeIfAbsent(eventId, ignored -> new LongAdder()).add(count)
            );
        } finally {
            bufferLock.readLock().unlock();
        }
    }
}
