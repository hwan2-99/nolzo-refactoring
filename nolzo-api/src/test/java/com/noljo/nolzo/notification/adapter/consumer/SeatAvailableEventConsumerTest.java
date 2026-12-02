package com.noljo.nolzo.notification.adapter.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.noljo.nolzo.notification.adapter.message.SeatAvailableEventMessage;
import com.noljo.nolzo.notification.application.port.in.HandleSeatAvailableUseCase;
import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import com.noljo.nolzo.notification.repository.KafkaInboxEventRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(properties = "app.kafka.consumer.enabled=true")
@ActiveProfiles("test")
@Import(SeatAvailableEventConsumer.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SeatAvailableEventConsumerTest {

    @Autowired
    private SeatAvailableEventConsumer seatAvailableEventConsumer;

    @Autowired
    private KafkaInboxEventRepository kafkaInboxEventRepository;

    @MockBean
    private HandleSeatAvailableUseCase handleSeatAvailableUseCase;

    @Test
    void 같은_messageId는_한_번만_처리한다() {
        SeatAvailableEventMessage message = createMessage(1000L);

        seatAvailableEventConsumer.consume(message);
        seatAvailableEventConsumer.consume(message);

        verify(handleSeatAvailableUseCase, times(1)).handle(toEvent(message));
        assertThat(kafkaInboxEventRepository.count()).isEqualTo(1);
    }

    @Test
    void 처리에_실패하면_Inbox_기록을_롤백해_재시도를_허용한다() {
        SeatAvailableEventMessage message = createMessage(1000L);
        doThrow(new RuntimeException("processing failed"))
                .when(handleSeatAvailableUseCase)
                .handle(toEvent(message));

        assertThatThrownBy(() -> seatAvailableEventConsumer.consume(message))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("processing failed");

        assertThat(kafkaInboxEventRepository.count()).isZero();
    }

    private SeatAvailableEventMessage createMessage(Long messageId) {
        return new SeatAvailableEventMessage(
                messageId,
                1L,
                10L,
                100L,
                "1구역",
                LocalDateTime.of(2026, 5, 4, 12, 0)
        );
    }

    private SeatAvailableEvent toEvent(SeatAvailableEventMessage message) {
        return new SeatAvailableEvent(
                message.eventId(),
                message.eventScheduleId(),
                message.seatId(),
                message.seatGrade(),
                message.availableAt()
        );
    }
}
