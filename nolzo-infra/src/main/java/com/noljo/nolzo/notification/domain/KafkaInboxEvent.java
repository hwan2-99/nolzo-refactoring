package com.noljo.nolzo.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "kafka_inbox_event",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_kafka_inbox_consumer_message",
                columnNames = {"consumer_name", "message_id"}
        ),
        indexes = @Index(
                name = "idx_kafka_inbox_processed_at",
                columnList = "processed_at"
        )
)
public class KafkaInboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String consumerName;

    @Column(nullable = false, updatable = false)
    private Long messageId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime processedAt;

    protected KafkaInboxEvent() {
    }

    public KafkaInboxEvent(String consumerName, Long messageId, LocalDateTime processedAt) {
        this.consumerName = consumerName;
        this.messageId = messageId;
        this.processedAt = processedAt;
    }
}
