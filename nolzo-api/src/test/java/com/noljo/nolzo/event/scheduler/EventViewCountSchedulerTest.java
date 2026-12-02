package com.noljo.nolzo.event.scheduler;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.out.EventViewCountPort;
import com.noljo.nolzo.event.service.EventViewCountBatchService;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventViewCountSchedulerTest {

    private final EventViewCountPort eventViewCountPort = mock(EventViewCountPort.class);
    private final EventViewCountBatchService batchService = mock(EventViewCountBatchService.class);
    private final EventViewCountScheduler scheduler = new EventViewCountScheduler(eventViewCountPort, batchService);

    @Test
    void Redis_배치를_DB에_반영한_후_완료_처리한다() {
        Map<Long, Long> batch = Map.of(1L, 3L);
        given(eventViewCountPort.prepareBatch()).willReturn(batch);

        scheduler.sync();

        verify(batchService).apply(batch);
        verify(eventViewCountPort).completeBatch();
    }

    @Test
    void DB_반영에_실패하면_Redis_배치를_완료_처리하지_않는다() {
        Map<Long, Long> batch = Map.of(1L, 3L);
        given(eventViewCountPort.prepareBatch()).willReturn(batch);
        willThrow(new IllegalStateException("DB 오류")).given(batchService).apply(batch);

        scheduler.sync();

        verify(eventViewCountPort, never()).completeBatch();
    }
}
