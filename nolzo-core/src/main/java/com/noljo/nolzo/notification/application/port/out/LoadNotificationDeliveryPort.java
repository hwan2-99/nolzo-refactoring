package com.noljo.nolzo.notification.application.port.out;

import com.noljo.nolzo.notification.domain.NotificationDelivery;
import java.util.Optional;

public interface LoadNotificationDeliveryPort {

    Optional<NotificationDelivery> findByDeliveryKey(String deliveryKey);
}
