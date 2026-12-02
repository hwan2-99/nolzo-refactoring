package com.noljo.nolzo.event.service;

import com.noljo.nolzo.event.application.port.in.EventViewCountUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EventViewCountService implements EventViewCountUseCase {

    private final EventViewCountBuffer eventViewCountBuffer;

    @Override
    public void record(Long eventId) {
        eventViewCountBuffer.increment(eventId);
    }
}
