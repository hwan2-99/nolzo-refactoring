package com.noljo.nolzo.notification.repository;

import com.noljo.nolzo.notification.domain.NotificationDelivery;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    Optional<NotificationDelivery> findByDeliveryKey(String deliveryKey);
}
