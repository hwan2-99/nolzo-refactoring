package com.noljo.nolzo.event.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.out.EventViewCountPort;
import com.noljo.nolzo.event.service.EventViewCountBuffer;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventViewCountBufferSchedulerTest {

    private final EventViewCountPort eventViewCountPort = mock(EventViewCountPort.class);
    private final EventViewCountBuffer buffer = new EventViewCountBuffer();
    private final EventViewCountBufferScheduler scheduler =
            new EventViewCountBufferScheduler(buffer, eventViewCountPort);

    @Test
    void 로컬_조회수를_합산해_Redis에_전달한다() {
        buffer.increment(1L);
        buffer.increment(1L);

        scheduler.flush();

        verify(eventViewCountPort).incrementAll(Map.of(1L, 2L));
        assertThat(buffer.drain()).isEmpty();
    }

    @Test
    void Redis_반영에_실패하면_로컬_버퍼로_복구한다() {
        buffer.increment(1L);
        doThrow(new RuntimeException("Redis 장애"))
                .when(eventViewCountPort).incrementAll(Map.of(1L, 1L));

        scheduler.flush();

        assertThat(buffer.drain()).containsEntry(1L, 1L);
    }
}
