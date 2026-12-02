package com.noljo.nolzo.outbox.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.noljo.nolzo.outbox.domain.OutboxEvent;
import com.noljo.nolzo.outbox.domain.OutboxEventStatus;
import com.noljo.nolzo.outbox.domain.OutboxEventType;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
class OutboxEventRepositoryTest {

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Test
    void 발행_가능_시각과_processing_만료_시간이_지난_이벤트만_조회한다() {
        LocalDateTime now = LocalDateTime.now();
        OutboxEvent pending = createEvent();
        OutboxEvent retryable = createFailedEvent(now.minusSeconds(1));
        OutboxEvent waitingForRetry = createFailedEvent(now.plusMinutes(1));
        OutboxEvent timedOut = createProcessingEvent(now.minusMinutes(2));
        OutboxEvent processing = createProcessingEvent(now);
        outboxEventRepository.saveAllAndFlush(List.of(
                pending,
                retryable,
                waitingForRetry,
                timedOut,
                processing
        ));

        List<OutboxEvent> result = outboxEventRepository.findPublishableEvents(
                OutboxEventStatus.PENDING,
                OutboxEventStatus.FAILED,
                OutboxEventStatus.PROCESSING,
                now,
                now.minusMinutes(1),
                PageRequest.of(0, 10)
        );

        assertThat(result)
                .extracting(OutboxEvent::getId)
                .containsExactly(pending.getId(), retryable.getId(), timedOut.getId());
    }

    private OutboxEvent createFailedEvent(LocalDateTime nextAttemptAt) {
        OutboxEvent event = createEvent();
        event.markProcessing(LocalDateTime.now());
        event.markFailed("failure", nextAttemptAt, 3);
        return event;
    }

    private OutboxEvent createProcessingEvent(LocalDateTime processingStartedAt) {
        OutboxEvent event = createEvent();
        event.markProcessing(processingStartedAt);
        return event;
    }

    private OutboxEvent createEvent() {
        return new OutboxEvent(
                "RESERVATION",
                100L,
                OutboxEventType.SEAT_AVAILABLE,
                "{}"
        );
    }
}
