package com.noljo.nolzo.event.adapter.out.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.event.application.port.out.EventCachePort;
import com.noljo.nolzo.event.dto.EventResponse;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class RedisEventCacheAdapter implements EventCachePort {

    private static final String EVENT_KEY_PREFIX = "cache:event:detail:";
    private static final String ALL_EVENTS_KEY = "cache:event:all";
    private static final TypeReference<List<EventResponse>> EVENT_LIST_TYPE = new TypeReference<>() {
    };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public RedisEventCacheAdapter(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${event.cache.ttl-seconds:10}") long ttlSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    @Override
    public Optional<EventResponse> findById(Long eventId) {
        return read(EVENT_KEY_PREFIX + eventId, EventResponse.class);
    }

    @Override
    public Optional<String> findByIdJson(Long eventId) {
        return readJson(EVENT_KEY_PREFIX + eventId);
    }

    @Override
    public void put(Long eventId, EventResponse event) {
        write(EVENT_KEY_PREFIX + eventId, event);
    }

    @Override
    public Optional<List<EventResponse>> findAll() {
        try {
            String value = redisTemplate.opsForValue().get(ALL_EVENTS_KEY);
            return value == null ? Optional.empty() : Optional.of(objectMapper.readValue(value, EVENT_LIST_TYPE));
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("공연 목록 캐시 조회 실패", exception);
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> findAllJson() {
        return readJson(ALL_EVENTS_KEY);
    }

    @Override
    public void putAll(List<EventResponse> events) {
        write(ALL_EVENTS_KEY, events);
    }

    @Override
    public void evict(Long eventId) {
        delete(EVENT_KEY_PREFIX + eventId);
    }

    @Override
    public void evictAll() {
        delete(ALL_EVENTS_KEY);
    }

    private <T> Optional<T> read(String key, Class<T> type) {
        try {
            String value = redisTemplate.opsForValue().get(key);
            return value == null ? Optional.empty() : Optional.of(objectMapper.readValue(value, type));
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("공연 캐시 조회 실패 - key={}", key, exception);
            return Optional.empty();
        }
    }

    private Optional<String> readJson(String key) {
        try {
            return Optional.ofNullable(redisTemplate.opsForValue().get(key));
        } catch (RuntimeException exception) {
            log.warn("공연 JSON 캐시 조회 실패 - key={}", key, exception);
            return Optional.empty();
        }
    }

    private void write(String key, Object value) {
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("공연 캐시 저장 실패 - key={}", key, exception);
        }
    }

    private void delete(String key) {
        try {
            redisTemplate.delete(key);
        } catch (RuntimeException exception) {
            log.warn("공연 캐시 삭제 실패 - key={}", key, exception);
        }
    }
}
