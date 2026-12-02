package com.noljo.nolzo.notification.adapter.message;

import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import java.time.LocalDateTime;

public record SeatAvailableEventMessage(
        Long messageId,
        Long eventId,
        Long eventScheduleId,
        Long seatId,
        String seatGrade,
        LocalDateTime availableAt
) {

    public static SeatAvailableEventMessage from(Long messageId, SeatAvailableEvent event) {
        return new SeatAvailableEventMessage(
                messageId,
                event.eventId(),
                event.eventScheduleId(),
                event.seatId(),
                event.seatGrade(),
                event.availableAt()
        );
    }
}
