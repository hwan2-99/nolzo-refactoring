package com.noljo.nolzo.event.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.event.application.port.in.EventUseCase;
import com.noljo.nolzo.event.application.port.in.EventViewCountUseCase;
import com.noljo.nolzo.event.service.EventJsonResponseService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class EventControllerTest {

    private final EventUseCase eventUseCase = mock(EventUseCase.class);
    private final EventViewCountUseCase eventViewCountUseCase = mock(EventViewCountUseCase.class);
    private final EventJsonResponseService eventJsonResponseService = mock(EventJsonResponseService.class);
    private final EventController controller = new EventController(
            eventUseCase,
            eventViewCountUseCase,
            eventJsonResponseService
    );

    @Test
    void 조회수_기록은_별도_API에서_버퍼에_맡기고_즉시_수락한다() {
        ResponseEntity<Void> response = controller.recordEventView(1L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        verify(eventViewCountUseCase).record(1L);
    }
}
