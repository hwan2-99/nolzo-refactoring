package com.noljo.nolzo.event.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventViewCountBatchServiceTest {

    private final EventPersistencePort eventPersistencePort = mock(EventPersistencePort.class);
    private final EventViewCountBatchService service = new EventViewCountBatchService(eventPersistencePort);

    @Test
    void Redis에_누적된_조회수를_DB에_합산한다() {
        service.apply(Map.of(1L, 3L, 2L, 5L));

        verify(eventPersistencePort).incrementViewCount(1L, 3L);
        verify(eventPersistencePort).incrementViewCount(2L, 5L);
    }
}
