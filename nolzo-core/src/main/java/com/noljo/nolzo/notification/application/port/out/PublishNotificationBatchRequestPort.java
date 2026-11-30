package com.noljo.nolzo.notification.application.port.out;

import com.noljo.nolzo.notification.domain.event.NotificationBatchRequest;
import java.util.concurrent.CompletableFuture;

public interface PublishNotificationBatchRequestPort {

    CompletableFuture<Void> publish(NotificationBatchRequest request);
}
