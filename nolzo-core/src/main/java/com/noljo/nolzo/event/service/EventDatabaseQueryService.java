package com.noljo.nolzo.event.service;

import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import com.noljo.nolzo.event.dto.EventResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventDatabaseQueryService {

    private final EventPersistencePort eventPersistencePort;

    @Transactional(readOnly = true)
    public EventResponse findById(Long eventId) {
        return eventPersistencePort.findById(eventId)
                .map(EventResponse::from)
                .orElseThrow(() -> new IllegalArgumentException(
                        "해당 이벤트가 존재하지 않습니다 id : " + eventId));
    }

    @Transactional(readOnly = true)
    public List<EventResponse> findAll() {
        return eventPersistencePort.findAll().stream()
                .map(EventResponse::from)
                .toList();
    }
}
