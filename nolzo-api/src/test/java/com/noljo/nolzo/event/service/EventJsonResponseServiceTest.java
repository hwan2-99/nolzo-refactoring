package com.noljo.nolzo.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.event.application.port.in.EventUseCase;
import com.noljo.nolzo.event.application.port.out.EventCachePort;
import com.noljo.nolzo.event.application.port.out.EventLocalCachePort;
import com.noljo.nolzo.event.dto.EventResponse;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EventJsonResponseServiceTest {

    private final EventCachePort eventCachePort = mock(EventCachePort.class);
    private final EventLocalCachePort eventLocalCachePort = mock(EventLocalCachePort.class);
    private final EventUseCase eventUseCase = mock(EventUseCase.class);
    private final EventJsonResponseService service = new EventJsonResponseService(
            eventCachePort,
            eventLocalCachePort,
            eventUseCase,
            new ObjectMapper().findAndRegisterModules()
    );

    @Test
    void L1_JSON_캐시가_있으면_Redis_조회_없이_반환하고_조회수만_기록한다() {
        String cachedJson = "{\"id\":1,\"title\":\"공연\"}";
        given(eventLocalCachePort.findById(1L)).willReturn(Optional.of(cachedJson));

        String result = service.findById(1L);

        assertThat(result).isEqualTo(cachedJson);
        verify(eventUseCase).recordView(1L);
        verify(eventUseCase, never()).findById(1L);
        verify(eventCachePort, never()).findByIdJson(1L);
    }

    @Test
    void 상세_JSON_캐시가_없으면_기존_조회_결과를_JSON으로_변환한다() {
        EventResponse response = EventResponse.builder().id(1L).title("공연").build();
        given(eventCachePort.findByIdJson(1L)).willReturn(Optional.empty());
        given(eventUseCase.findById(1L)).willReturn(response);

        String result = service.findById(1L);

        assertThat(result).contains("\"id\":1", "\"title\":\"공연\"");
        verify(eventUseCase).findById(1L);
        verify(eventUseCase, never()).recordView(1L);
    }

    @Test
    void L1_캐시가_없고_Redis에_있으면_L1에_저장한다() {
        String cachedJson = "{\"id\":1}";
        given(eventLocalCachePort.findById(1L)).willReturn(Optional.empty());
        given(eventCachePort.findByIdJson(1L)).willReturn(Optional.of(cachedJson));

        String result = service.findById(1L);

        assertThat(result).isEqualTo(cachedJson);
        verify(eventLocalCachePort).put(1L, cachedJson);
        verify(eventUseCase).recordView(1L);
        verify(eventUseCase, never()).findById(1L);
    }
}
