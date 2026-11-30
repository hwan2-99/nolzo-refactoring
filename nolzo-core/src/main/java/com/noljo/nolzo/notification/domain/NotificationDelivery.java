package com.noljo.nolzo.notification.domain;

import com.noljo.nolzo.global.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "notification_delivery",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_notification_delivery_key",
                columnNames = "delivery_key"
        ),
        indexes = @Index(
                name = "idx_notification_delivery_status",
                columnList = "status, processing_started_at"
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDelivery extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_delivery_id")
    private Long id;

    @Column(name = "delivery_key", updatable = false)
    private String deliveryKey;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "event_schedule_id", nullable = false)
    private Long eventScheduleId;

    @Column(name = "seat_grade", nullable = false)
    private String seatGrade;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false)
    private NotificationChannel channel;

    @Column(name = "recipient", nullable = false)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private NotificationDeliveryStatus status;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "processing_started_at")
    private LocalDateTime processingStartedAt;

    @Column(name = "attempt_count")
    private Integer attemptCount;

    public NotificationDelivery(
            String deliveryKey,
            Long subscriptionId,
            Long memberId,
            Long eventId,
            Long eventScheduleId,
            String seatGrade,
            NotificationChannel channel,
            String recipient
    ) {
        this.deliveryKey = deliveryKey;
        this.subscriptionId = subscriptionId;
        this.memberId = memberId;
        this.eventId = eventId;
        this.eventScheduleId = eventScheduleId;
        this.seatGrade = seatGrade;
        this.channel = channel;
        this.recipient = recipient;
        markProcessing(LocalDateTime.now());
    }

    public void markProcessing(LocalDateTime startedAt) {
        this.status = NotificationDeliveryStatus.PROCESSING;
        this.processingStartedAt = startedAt;
        this.failureReason = null;
        this.attemptCount = this.attemptCount == null ? 1 : this.attemptCount + 1;
    }

    public void markSent(LocalDateTime sentAt) {
        this.status = NotificationDeliveryStatus.SENT;
        this.sentAt = sentAt;
        this.processingStartedAt = null;
        this.failureReason = null;
    }

    public void markFailed(String failureReason) {
        this.status = NotificationDeliveryStatus.FAILED;
        this.processingStartedAt = null;
        this.failureReason = failureReason;
    }
}
