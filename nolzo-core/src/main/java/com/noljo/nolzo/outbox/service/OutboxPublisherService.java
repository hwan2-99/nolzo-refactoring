package com.noljo.nolzo.outbox.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noljo.nolzo.notification.application.port.out.PublishSeatAvailableEventPort;
import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import com.noljo.nolzo.outbox.application.port.out.LoadOutboxEventPort;
import com.noljo.nolzo.outbox.application.port.out.RecordOutboxPublishMetricsPort;
import com.noljo.nolzo.outbox.application.port.out.SaveOutboxEventPort;
import com.noljo.nolzo.outbox.domain.OutboxEvent;
import com.noljo.nolzo.outbox.domain.OutboxEventStatus;
import com.noljo.nolzo.outbox.domain.OutboxEventType;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxPublisherService {

    private final LoadOutboxEventPort loadOutboxEventPort;
    private final SaveOutboxEventPort saveOutboxEventPort;
    private final RecordOutboxPublishMetricsPort recordOutboxPublishMetricsPort;
    private final PublishSeatAvailableEventPort publishSeatAvailableEventPort;
    private final ObjectMapper objectMapper;

    @Value("${app.outbox.publish.batch-size:100}")
    private int batchSize;

    @Value("${app.outbox.publish.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.outbox.publish.initial-backoff-ms:5000}")
    private long initialBackoffMs;

    @Value("${app.outbox.publish.max-backoff-ms:300000}")
    private long maxBackoffMs;

    @Value("${app.outbox.publish.processing-timeout-ms:180000}")
    private long processingTimeoutMs;

    public void publishPendingEvents() {
        LocalDateTime now = LocalDateTime.now();
        List<OutboxEvent> events = loadOutboxEventPort.findPublishableEvents(
                batchSize,
                now,
                now.minus(Duration.ofMillis(processingTimeoutMs))
        );

        for (OutboxEvent outboxEvent : events) {
            publish(outboxEvent);
        }
    }

    private void publish(OutboxEvent outboxEvent) {
        long startedNanos = System.nanoTime();
        LocalDateTime startedAt = LocalDateTime.now();
        if (outboxEvent.getStatus() == OutboxEventStatus.PROCESSING) {
            log.warn("Timed out Outbox event will be retried. outboxEventId={}", outboxEvent.getId());
        }
        outboxEvent.markProcessing(startedAt);
        saveOutboxEventPort.save(outboxEvent);

        try {
            if (outboxEvent.getEventType() == OutboxEventType.SEAT_AVAILABLE) {
                SeatAvailableEvent event = objectMapper.readValue(
                        outboxEvent.getPayload(),
                        SeatAvailableEvent.class
                );
                publishSeatAvailableEventPort.publish(outboxEvent.getId(), event).join();
                outboxEvent.markPublished(LocalDateTime.now());
                saveOutboxEventPort.save(outboxEvent);
                recordOutboxPublishMetricsPort.recordSuccess(elapsedSince(startedNanos));
                return;
            }

            outboxEvent.markDead("지원하지 않는 이벤트 타입입니다.");
            saveOutboxEventPort.save(outboxEvent);
            recordOutboxPublishMetricsPort.recordFailure(elapsedSince(startedNanos));
            recordOutboxPublishMetricsPort.recordDead();
        } catch (Exception e) {
            log.error("Outbox publish failed. outboxEventId={}", outboxEvent.getId(), e);
            long backoffMs = calculateBackoffMs(outboxEvent.getRetryCount());
            outboxEvent.markFailed(
                    resolveErrorMessage(e),
                    LocalDateTime.now().plus(Duration.ofMillis(backoffMs)),
                    maxAttempts
            );
            saveOutboxEventPort.save(outboxEvent);
            recordOutboxPublishMetricsPort.recordFailure(elapsedSince(startedNanos));
            if (outboxEvent.getStatus() == OutboxEventStatus.DEAD) {
                recordOutboxPublishMetricsPort.recordDead();
            }
        }
    }

    private Duration elapsedSince(long startedNanos) {
        return Duration.ofNanos(System.nanoTime() - startedNanos);
    }

    private long calculateBackoffMs(int retryCount) {
        long multiplier = 1L << Math.min(retryCount, 30);
        if (initialBackoffMs > maxBackoffMs / multiplier) {
            return maxBackoffMs;
        }
        return Math.min(initialBackoffMs * multiplier, maxBackoffMs);
    }

    private String resolveErrorMessage(Exception exception) {
        Throwable cause = exception.getCause();
        if (cause != null && cause.getMessage() != null) {
            return cause.getMessage();
        }
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName()
                : exception.getMessage();
    }
}
