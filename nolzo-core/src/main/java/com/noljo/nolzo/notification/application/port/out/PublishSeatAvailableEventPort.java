package com.noljo.nolzo.notification.application.port.out;

import com.noljo.nolzo.notification.domain.event.SeatAvailableEvent;
import java.util.concurrent.CompletableFuture;

public interface PublishSeatAvailableEventPort {

    CompletableFuture<Void> publish(Long messageId, SeatAvailableEvent event);
}
