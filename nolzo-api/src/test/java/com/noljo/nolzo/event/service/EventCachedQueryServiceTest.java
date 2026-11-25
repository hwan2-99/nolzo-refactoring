package com.noljo.nolzo.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.out.EventCachePort;
import com.noljo.nolzo.event.dto.EventResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EventCachedQueryServiceTest {

    private final EventCachePort eventCachePort = mock(EventCachePort.class);
    private final EventDatabaseQueryService databaseQueryService = mock(EventDatabaseQueryService.class);
    private final EventCachedQueryService service = new EventCachedQueryService(
            eventCachePort,
            databaseQueryService
    );

    @Test
    void 상세_캐시가_있으면_DB를_조회하지_않는다() {
        EventResponse cached = EventResponse.builder().id(1L).title("공연").build();
        given(eventCachePort.findById(1L)).willReturn(Optional.of(cached));

        EventResponse result = service.findById(1L);

        assertThat(result).isSameAs(cached);
        verify(databaseQueryService, never()).findById(1L);
    }

    @Test
    void 상세_캐시가_없으면_DB_결과를_캐시에_저장한다() {
        EventResponse loaded = EventResponse.builder().id(1L).title("공연").build();
        given(eventCachePort.findById(1L)).willReturn(Optional.empty());
        given(databaseQueryService.findById(1L)).willReturn(loaded);

        EventResponse result = service.findById(1L);

        assertThat(result).isSameAs(loaded);
        verify(databaseQueryService).findById(1L);
        verify(eventCachePort).put(1L, loaded);
    }

    @Test
    void 목록_캐시가_있으면_DB를_조회하지_않는다() {
        List<EventResponse> cached = List.of(EventResponse.builder().id(1L).build());
        given(eventCachePort.findAll()).willReturn(Optional.of(cached));

        List<EventResponse> result = service.findAll();

        assertThat(result).isSameAs(cached);
        verify(databaseQueryService, never()).findAll();
    }
}
