package com.noljo.nolzo.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.in.EventUseCase;
import com.noljo.nolzo.event.application.port.in.EventViewCountUseCase;
import com.noljo.nolzo.event.cache.EventEdgeCachePolicy;
import com.noljo.nolzo.event.service.EventJsonResponseService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class EventControllerTest {

    private final EventUseCase eventUseCase = mock(EventUseCase.class);
    private final EventViewCountUseCase eventViewCountUseCase = mock(EventViewCountUseCase.class);
    private final EventJsonResponseService eventJsonResponseService = mock(EventJsonResponseService.class);
    private final EventEdgeCachePolicy edgeCachePolicy = new EventEdgeCachePolicy(1, 30, 30, 300);
    private final EventController controller = new EventController(
            eventUseCase,
            eventViewCountUseCase,
            eventJsonResponseService,
            edgeCachePolicy
    );

    @Test
    void 공연_목록은_공유_캐시_헤더와_함께_반환한다() {
        given(eventJsonResponseService.findAll()).willReturn("[]");

        ResponseEntity<String> response = controller.getAllEvents();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL))
                .isEqualTo("public, max-age=1, s-maxage=30, stale-while-revalidate=30, stale-if-error=300");
        assertThat(response.getHeaders().getFirst(HttpHeaders.VARY)).isEqualTo(HttpHeaders.ACCEPT_ENCODING);
    }

    @Test
    void 공연_상세는_공유_캐시_헤더와_함께_반환한다() {
        given(eventJsonResponseService.findById(1L)).willReturn("{\"id\":1}");

        ResponseEntity<String> response = controller.getEventDetail(1L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL))
                .contains("s-maxage=30", "stale-while-revalidate=30");
    }

    @Test
    void 조회수_기록은_별도_API에서_버퍼에_맡기고_즉시_수락한다() {
        ResponseEntity<Void> response = controller.recordEventView(1L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        verify(eventViewCountUseCase).record(1L);
    }
}
