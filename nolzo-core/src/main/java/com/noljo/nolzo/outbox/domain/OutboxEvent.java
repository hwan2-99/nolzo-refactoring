package com.noljo.nolzo.outbox.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "outbox_event",
        indexes = {
                @Index(name = "idx_outbox_retry", columnList = "status, next_attempt_at, id"),
                @Index(name = "idx_outbox_processing", columnList = "status, processing_started_at, id")
        }
)
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String aggregateType;

    private Long aggregateId;

    @Enumerated(EnumType.STRING)
    private OutboxEventType eventType;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    private OutboxEventStatus status;

    private int retryCount;

    private LocalDateTime nextAttemptAt;

    private LocalDateTime processingStartedAt;

    @Column(columnDefinition = "TEXT")
    private String lastErrorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime publishedAt;

    protected OutboxEvent() {
    }

    public OutboxEvent(
            String aggregateType,
            Long aggregateId,
            OutboxEventType eventType,
            String payload
    ) {
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = OutboxEventStatus.PENDING;
        this.retryCount = 0;
        this.createdAt = LocalDateTime.now();
    }

    public void markProcessing(LocalDateTime processingStartedAt) {
        this.status = OutboxEventStatus.PROCESSING;
        this.processingStartedAt = processingStartedAt;
        this.nextAttemptAt = null;
    }

    public void markPublished(LocalDateTime publishedAt) {
        this.status = OutboxEventStatus.PUBLISHED;
        this.publishedAt = publishedAt;
        this.processingStartedAt = null;
        this.nextAttemptAt = null;
        this.lastErrorMessage = null;
    }

    public void markFailed(String message, LocalDateTime nextAttemptAt, int maxAttempts) {
        this.retryCount++;
        this.lastErrorMessage = message;
        this.processingStartedAt = null;

        if (this.retryCount >= maxAttempts) {
            this.status = OutboxEventStatus.DEAD;
            this.nextAttemptAt = null;
            return;
        }

        this.status = OutboxEventStatus.FAILED;
        this.nextAttemptAt = nextAttemptAt;
    }

    public void markDead(String message) {
        this.status = OutboxEventStatus.DEAD;
        this.lastErrorMessage = message;
        this.processingStartedAt = null;
        this.nextAttemptAt = null;
    }

    public Long getId() {
        return id;
    }

    public OutboxEventType getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxEventStatus getStatus() {
        return status;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public LocalDateTime getNextAttemptAt() {
        return nextAttemptAt;
    }

    public LocalDateTime getProcessingStartedAt() {
        return processingStartedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }
}
