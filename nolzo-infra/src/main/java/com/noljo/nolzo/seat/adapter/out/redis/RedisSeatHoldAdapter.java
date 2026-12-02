package com.noljo.nolzo.seat.adapter.out.redis;

import com.noljo.nolzo.seat.application.port.out.SeatHoldPort;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RedisSeatHoldAdapter implements SeatHoldPort {

    private static final String KEY_PREFIX = "seat:hold:";

    private static final DefaultRedisScript<Long> HOLD_SCRIPT = new DefaultRedisScript<>("""
            for _, key in ipairs(KEYS) do
                local currentOwner = redis.call('get', key)
                if currentOwner and currentOwner ~= ARGV[1] then
                    return 0
                end
            end

            for _, key in ipairs(KEYS) do
                redis.call('psetex', key, ARGV[2], ARGV[1])
            end

            return 1
            """, Long.class);

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>("""
            local released = 0

            for _, key in ipairs(KEYS) do
                if redis.call('get', key) == ARGV[1] then
                    redis.call('del', key)
                    released = released + 1
                end
            end

            return released
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean tryHold(List<Long> seatIds, String owner, Duration ttl) {
        validateArguments(seatIds, owner, ttl);

        Long result = redisTemplate.execute(
                HOLD_SCRIPT,
                toKeys(seatIds),
                owner,
                String.valueOf(ttl.toMillis())
        );

        return Long.valueOf(1L).equals(result);
    }

    @Override
    public void release(List<Long> seatIds, String owner) {
        if (seatIds == null || seatIds.isEmpty() || owner == null || owner.isBlank()) {
            return;
        }

        redisTemplate.execute(RELEASE_SCRIPT, toKeys(seatIds), owner);
    }

    private List<String> toKeys(List<Long> seatIds) {
        return seatIds.stream()
                .map(id -> KEY_PREFIX + id)
                .toList();
    }

    private void validateArguments(List<Long> seatIds, String owner, Duration ttl) {
        if (seatIds == null || seatIds.isEmpty()) {
            throw new IllegalArgumentException("선점할 좌석이 필요합니다.");
        }
        if (seatIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("유효하지 않은 좌석 ID가 포함되어 있습니다.");
        }
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("좌석 선점 소유자가 필요합니다.");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("좌석 선점 만료 시간은 0보다 커야 합니다.");
        }
    }
}
