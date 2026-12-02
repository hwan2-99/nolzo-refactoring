package com.noljo.nolzo.event.service;

import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventViewCountBatchService {

    private final EventPersistencePort eventPersistencePort;

    @Transactional
    public void apply(Map<Long, Long> viewCounts) {
        viewCounts.forEach(eventPersistencePort::incrementViewCount);
    }
}
