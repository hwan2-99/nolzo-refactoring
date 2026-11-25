package com.noljo.nolzo.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.out.EventImageUploadPort;
import com.noljo.nolzo.event.application.port.out.EventPersistencePort;
import com.noljo.nolzo.event.application.port.out.EventLocalCachePort;
import com.noljo.nolzo.event.dto.EventResponse;
import com.noljo.nolzo.seat.application.port.in.SeatUseCase;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;

class EventServiceViewCountTest {

    private final EventPersistencePort eventPersistencePort = mock(EventPersistencePort.class);
    private final EventViewCountBuffer eventViewCountBuffer = mock(EventViewCountBuffer.class);
    private final EventCachedQueryService eventCachedQueryService = mock(EventCachedQueryService.class);
    private final EventService eventService = new EventService(
            eventPersistencePort,
            mock(SeatUseCase.class),
            mock(EventImageUploadPort.class),
            mock(EventRecommendService.class),
            eventViewCountBuffer,
            eventCachedQueryService,
            mock(EventLocalCachePort.class),
            mock(EntityManager.class)
    );

    @Test
    void 상세_조회는_DB_엔티티를_변경하지_않고_조회수_증가를_위임한다() {
        EventResponse event = EventResponse.builder().id(1L).title("공연").viewCount(0L).build();
        given(eventCachedQueryService.findById(1L)).willReturn(event);

        eventService.findById(1L);

        assertThat(event.getViewCount()).isZero();
        verify(eventViewCountBuffer).increment(1L);
    }
}
