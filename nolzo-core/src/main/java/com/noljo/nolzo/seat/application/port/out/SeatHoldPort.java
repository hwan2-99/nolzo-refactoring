package com.noljo.nolzo.seat.application.port.out;

import java.time.Duration;
import java.util.List;

public interface SeatHoldPort {

    boolean tryHold(List<Long> seatIds, String owner, Duration ttl);

    void release(List<Long> seatIds, String owner);
}
