package com.noljo.nolzo.event.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

class EventViewCountServiceTest {

    private final EventViewCountBuffer eventViewCountBuffer = mock(EventViewCountBuffer.class);
    private final EventViewCountService service = new EventViewCountService(eventViewCountBuffer);

    @Test
    void 조회수_기록을_로컬_버퍼에_위임한다() {
        service.record(1L);

        verify(eventViewCountBuffer).increment(1L);
    }
}
