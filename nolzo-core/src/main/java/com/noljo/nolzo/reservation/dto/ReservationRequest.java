package com.noljo.nolzo.reservation.dto;

import com.noljo.nolzo.seat.entity.Seat;
import java.util.List;

public record ReservationRequest(
        Long eventId,
        List<Seat> seats) {
    public int calculateTotalPrice() {
        return seats.stream()
                .mapToInt(Seat::getPrice)
                .sum();
    }

    public String idempotencyFingerprint() {
        String seatIds = seats == null
                ? "null"
                : seats.stream()
                        .map(seat -> seat == null || seat.getId() == null ? "null" : seat.getId().toString())
                        .sorted()
                        .reduce((left, right) -> left + "," + right)
                        .orElse("");
        return eventId + "|" + seatIds;
    }
}
