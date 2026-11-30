package com.noljo.nolzo.domain.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.notification.application.port.out.PublishSeatAvailableEventPort;
import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import com.noljo.nolzo.outbox.application.port.out.LoadOutboxEventPort;
import com.noljo.nolzo.outbox.application.port.out.RecordOutboxPublishMetricsPort;
import com.noljo.nolzo.outbox.application.port.out.SaveOutboxEventPort;
import com.noljo.nolzo.outbox.domain.OutboxEvent;
import com.noljo.nolzo.outbox.domain.OutboxEventStatus;
import com.noljo.nolzo.outbox.domain.OutboxEventType;
import com.noljo.nolzo.outbox.service.OutboxPublisherService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherServiceTest {

    private static final Long MESSAGE_ID = 1000L;

    @Mock
    private LoadOutboxEventPort loadOutboxEventPort;

    @Mock
    private SaveOutboxEventPort saveOutboxEventPort;

    @Mock
    private PublishSeatAvailableEventPort publishSeatAvailableEventPort;

    @Mock
    private RecordOutboxPublishMetricsPort recordOutboxPublishMetricsPort;

    private ObjectMapper objectMapper;
    private OutboxPublisherService outboxPublisherService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().findAndRegisterModules();
        outboxPublisherService = new OutboxPublisherService(
                loadOutboxEventPort,
                saveOutboxEventPort,
                recordOutboxPublishMetricsPort,
                publishSeatAvailableEventPort,
                objectMapper
        );
        ReflectionTestUtils.setField(outboxPublisherService, "batchSize", 10);
        ReflectionTestUtils.setField(outboxPublisherService, "maxAttempts", 3);
        ReflectionTestUtils.setField(outboxPublisherService, "initialBackoffMs", 100L);
        ReflectionTestUtils.setField(outboxPublisherService, "maxBackoffMs", 1000L);
        ReflectionTestUtils.setField(outboxPublisherService, "processingTimeoutMs", 1000L);
    }

    @Test
    void pending_outbox_이벤트를_발행하면_published_상태로_변경된다() throws Exception {
        SeatAvailableEvent event = createEvent();
        OutboxEvent outboxEvent = createOutboxEvent(event);
        givenPublishable(outboxEvent);
        when(publishSeatAvailableEventPort.publish(MESSAGE_ID, event))
                .thenReturn(CompletableFuture.completedFuture(null));

        outboxPublisherService.publishPendingEvents();

        verify(publishSeatAvailableEventPort).publish(MESSAGE_ID, event);
        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.PUBLISHED);
        assertThat(outboxEvent.getPublishedAt()).isNotNull();
    }

    @Test
    void Kafka_ACK가_실패하면_failed_상태와_다음_재시도_시각을_기록한다() throws Exception {
        SeatAvailableEvent event = createEvent();
        OutboxEvent outboxEvent = createOutboxEvent(event);
        givenPublishable(outboxEvent);
        when(publishSeatAvailableEventPort.publish(MESSAGE_ID, event))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("publish failed")));

        outboxPublisherService.publishPendingEvents();

        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        assertThat(outboxEvent.getRetryCount()).isEqualTo(1);
        assertThat(outboxEvent.getNextAttemptAt()).isAfter(outboxEvent.getCreatedAt());
    }

    @Test
    void 최대_시도_횟수를_초과하면_dead_상태로_변경된다() throws Exception {
        SeatAvailableEvent event = createEvent();
        OutboxEvent outboxEvent = createOutboxEvent(event);
        outboxEvent.markProcessing(LocalDateTime.now());
        outboxEvent.markFailed("first", LocalDateTime.now().minusSeconds(1), 3);
        outboxEvent.markProcessing(LocalDateTime.now());
        outboxEvent.markFailed("second", LocalDateTime.now().minusSeconds(1), 3);
        givenPublishable(outboxEvent);
        when(publishSeatAvailableEventPort.publish(MESSAGE_ID, event))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("third")));

        outboxPublisherService.publishPendingEvents();

        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.DEAD);
        assertThat(outboxEvent.getRetryCount()).isEqualTo(3);
        assertThat(outboxEvent.getNextAttemptAt()).isNull();
        verify(recordOutboxPublishMetricsPort).recordDead();
    }

    @Test
    void 처리_시간을_초과한_processing_이벤트는_다시_발행한다() throws Exception {
        SeatAvailableEvent event = createEvent();
        OutboxEvent outboxEvent = createOutboxEvent(event);
        outboxEvent.markProcessing(LocalDateTime.now().minusSeconds(2));
        givenPublishable(outboxEvent);
        when(publishSeatAvailableEventPort.publish(MESSAGE_ID, event))
                .thenReturn(CompletableFuture.completedFuture(null));

        outboxPublisherService.publishPendingEvents();

        verify(publishSeatAvailableEventPort).publish(MESSAGE_ID, event);
        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.PUBLISHED);
    }

    private void givenPublishable(OutboxEvent outboxEvent) {
        when(loadOutboxEventPort.findPublishableEvents(eq(10), any(), any()))
                .thenReturn(List.of(outboxEvent));
    }

    private SeatAvailableEvent createEvent() {
        return new SeatAvailableEvent(
                1L,
                10L,
                100L,
                "1구역",
                LocalDateTime.of(2026, 5, 4, 12, 0)
        );
    }

    private OutboxEvent createOutboxEvent(SeatAvailableEvent event) throws Exception {
        OutboxEvent outboxEvent = new OutboxEvent(
                "RESERVATION",
                100L,
                OutboxEventType.SEAT_AVAILABLE,
                objectMapper.writeValueAsString(event)
        );
        ReflectionTestUtils.setField(outboxEvent, "id", MESSAGE_ID);
        return outboxEvent;
    }
}
