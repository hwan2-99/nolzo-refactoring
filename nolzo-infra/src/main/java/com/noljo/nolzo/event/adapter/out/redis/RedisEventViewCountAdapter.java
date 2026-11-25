package com.noljo.nolzo.event.adapter.out.redis;

import com.noljo.nolzo.event.application.port.out.EventViewCountPort;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RedisEventViewCountAdapter implements EventViewCountPort {

    private static final String ACTIVE_KEY = "event:view-count:active";
    private static final String PROCESSING_KEY = "event:view-count:processing";

    private final StringRedisTemplate redisTemplate;

    @Override
    public void increment(Long eventId) {
        redisTemplate.opsForHash().increment(ACTIVE_KEY, eventId.toString(), 1L);
    }

    @Override
    public void incrementAll(Map<Long, Long> viewCounts) {
        viewCounts.forEach((eventId, count) ->
                redisTemplate.opsForHash().increment(ACTIVE_KEY, eventId.toString(), count)
        );
    }

    @Override
    public Map<Long, Long> prepareBatch() {
        if (!Boolean.TRUE.equals(redisTemplate.hasKey(PROCESSING_KEY))) {
            if (!Boolean.TRUE.equals(redisTemplate.hasKey(ACTIVE_KEY))) {
                return Map.of();
            }

            try {
                redisTemplate.rename(ACTIVE_KEY, PROCESSING_KEY);
            } catch (DataAccessException exception) {
                if (!Boolean.TRUE.equals(redisTemplate.hasKey(PROCESSING_KEY))) {
                    throw exception;
                }
            }
        }

        Map<Long, Long> batch = new LinkedHashMap<>();
        redisTemplate.opsForHash().entries(PROCESSING_KEY).forEach((eventId, count) ->
                batch.put(Long.valueOf(eventId.toString()), Long.valueOf(count.toString()))
        );
        return batch;
    }

    @Override
    public void completeBatch() {
        redisTemplate.delete(PROCESSING_KEY);
    }
}
