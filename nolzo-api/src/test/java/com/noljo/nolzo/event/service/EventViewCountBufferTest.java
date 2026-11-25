package com.noljo.nolzo.event.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class EventViewCountBufferTest {

    private final EventViewCountBuffer buffer = new EventViewCountBuffer();

    @Test
    void 조회수를_이벤트별로_합산해서_비운다() {
        buffer.increment(1L);
        buffer.increment(1L);
        buffer.increment(2L);

        assertThat(buffer.drain()).containsExactlyInAnyOrderEntriesOf(Map.of(1L, 2L, 2L, 1L));
        assertThat(buffer.drain()).isEmpty();
    }

    @Test
    void 외부_저장에_실패한_배치를_복구할_수_있다() {
        buffer.restore(Map.of(1L, 3L));
        buffer.increment(1L);

        assertThat(buffer.drain()).containsEntry(1L, 4L);
    }
}
