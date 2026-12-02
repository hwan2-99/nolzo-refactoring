package com.noljo.nolzo.seat.adapter.out.redis;

import static org.assertj.core.api.Assertions.assertThat;

import com.noljo.nolzo.seat.application.port.out.SeatHoldPort;
import com.noljo.nolzo.support.annotation.RedisIntegrationTest;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@RedisIntegrationTest
class RedisSeatHoldAdapterTest {

    private static final Duration HOLD_TTL = Duration.ofMinutes(5);

    @Autowired
    private SeatHoldPort seatHoldPort;

    @Test
    void 여러_좌석은_모두_비어_있을_때만_한번에_선점한다() {
        assertThat(seatHoldPort.tryHold(List.of(1L), "owner-1", HOLD_TTL)).isTrue();

        assertThat(seatHoldPort.tryHold(List.of(1L, 2L), "owner-2", HOLD_TTL)).isFalse();
        assertThat(seatHoldPort.tryHold(List.of(2L), "owner-3", HOLD_TTL)).isTrue();
    }

    @Test
    void 같은_멱등_요청_소유자는_좌석을_다시_선점할_수_있다() {
        assertThat(seatHoldPort.tryHold(List.of(1L, 2L), "member-1:key-1", HOLD_TTL)).isTrue();

        assertThat(seatHoldPort.tryHold(List.of(1L, 2L), "member-1:key-1", HOLD_TTL)).isTrue();
        assertThat(seatHoldPort.tryHold(List.of(1L, 2L), "member-1:key-2", HOLD_TTL)).isFalse();
    }

    @Test
    void 좌석은_선점한_소유자만_해제할_수_있다() {
        assertThat(seatHoldPort.tryHold(List.of(1L), "owner-1", HOLD_TTL)).isTrue();

        seatHoldPort.release(List.of(1L), "owner-2");
        assertThat(seatHoldPort.tryHold(List.of(1L), "owner-2", HOLD_TTL)).isFalse();

        seatHoldPort.release(List.of(1L), "owner-1");
        assertThat(seatHoldPort.tryHold(List.of(1L), "owner-2", HOLD_TTL)).isTrue();
    }
}
