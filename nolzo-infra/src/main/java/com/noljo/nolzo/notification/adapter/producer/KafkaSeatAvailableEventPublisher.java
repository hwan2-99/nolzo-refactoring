package com.noljo.nolzo.notification.adapter.producer;

import com.noljo.nolzo.notification.adapter.message.SeatAvailableEventMessage;
import com.noljo.nolzo.notification.application.port.out.PublishSeatAvailableEventPort;
import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaSeatAvailableEventPublisher implements PublishSeatAvailableEventPort {

    private final KafkaTemplate<String, SeatAvailableEventMessage> kafkaTemplate;

    @Value("${app.kafka.topics.seat-available}")
    private String seatAvailableTopic;

    @Override
    public CompletableFuture<Void> publish(Long messageId, SeatAvailableEvent event) {
        SeatAvailableEventMessage message = SeatAvailableEventMessage.from(messageId, event);
        String key = String.valueOf(event.eventScheduleId());

        return kafkaTemplate.send(seatAvailableTopic, key, message)
                .thenRun(() -> log.info(
                        "SeatAvailableEvent acknowledged by Kafka. topic={}, key={}, seatId={}",
                        seatAvailableTopic, key, event.seatId()
                ));
    }
}
