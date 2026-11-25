package com.noljo.nolzo.event.application.port.out;

import java.util.Map;

public interface EventViewCountPort {

    void increment(Long eventId);

    void incrementAll(Map<Long, Long> viewCounts);

    Map<Long, Long> prepareBatch();

    void completeBatch();
}
