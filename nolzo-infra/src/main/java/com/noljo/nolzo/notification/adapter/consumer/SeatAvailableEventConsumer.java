package com.noljo.nolzo.notification.adapter.consumer;

import com.noljo.nolzo.notification.adapter.message.SeatAvailableEventMessage;
import com.noljo.nolzo.notification.application.port.in.HandleSeatAvailableUseCase;
import com.noljo.nolzo.notification.domain.KafkaInboxEvent;
import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import com.noljo.nolzo.notification.repository.KafkaInboxEventRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.kafka.consumer.enabled", havingValue = "true")
public class SeatAvailableEventConsumer {

    private static final String CONSUMER_NAME = "seat-available-notification";

    private final HandleSeatAvailableUseCase handleSeatAvailableUseCase;
    private final KafkaInboxEventRepository kafkaInboxEventRepository;

    @KafkaListener(
            topics = "${app.kafka.topics.seat-available}",
            groupId = "${app.kafka.consumer.group-id}"
    )
    @Transactional
    public void consume(SeatAvailableEventMessage message) {
        if (message.messageId() != null && kafkaInboxEventRepository.existsByConsumerNameAndMessageId(
                CONSUMER_NAME,
                message.messageId()
        )) {
            log.info("Duplicated SeatAvailableEvent skipped. messageId={}", message.messageId());
            return;
        }

        if (message.messageId() != null) {
            kafkaInboxEventRepository.saveAndFlush(new KafkaInboxEvent(
                    CONSUMER_NAME,
                    message.messageId(),
                    LocalDateTime.now()
            ));
        } else {
            log.warn("SeatAvailableEvent without messageId cannot be deduplicated. seatId={}", message.seatId());
        }

        log.info("SeatAvailableEvent received from Kafka. messageId={}, scheduleId={}, seatId={}",
                message.messageId(), message.eventScheduleId(), message.seatId());

        handleSeatAvailableUseCase.handle(new SeatAvailableEvent(
                message.eventId(),
                message.eventScheduleId(),
                message.seatId(),
                message.seatGrade(),
                message.availableAt()
        ));
    }
}
