package com.noljo.nolzo.event.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.event.application.port.in.EventUseCase;
import com.noljo.nolzo.event.application.port.out.EventCachePort;
import com.noljo.nolzo.event.application.port.out.EventLocalCachePort;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EventJsonResponseService {

    private final EventCachePort eventCachePort;
    private final EventLocalCachePort eventLocalCachePort;
    private final EventUseCase eventUseCase;
    private final ObjectMapper objectMapper;

    public String findById(Long eventId) {
        return eventLocalCachePort.findById(eventId)
                .map(json -> {
                    eventUseCase.recordView(eventId);
                    return json;
                })
                .orElseGet(() -> findByIdFromRedisOrDatabase(eventId));
    }

    public String findAll() {
        return eventLocalCachePort.findAll()
                .orElseGet(this::findAllFromRedisOrDatabase);
    }

    private String findByIdFromRedisOrDatabase(Long eventId) {
        Optional<String> cachedJson = eventCachePort.findByIdJson(eventId);
        if (cachedJson.isPresent()) {
            String json = cachedJson.get();
            eventLocalCachePort.put(eventId, json);
            eventUseCase.recordView(eventId);
            return json;
        }

        String json = writeJson(eventUseCase.findById(eventId));
        eventLocalCachePort.put(eventId, json);
        return json;
    }

    private String findAllFromRedisOrDatabase() {
        String json = eventCachePort.findAllJson()
                .orElseGet(() -> writeJson(eventUseCase.findAll()));
        eventLocalCachePort.putAll(json);
        return json;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("공연 응답 JSON 변환에 실패했습니다.", exception);
        }
    }
}
