package com.noljo.nolzo.notification.service;

import com.noljo.nolzo.notification.application.port.out.LoadNotificationDeliveryPort;
import com.noljo.nolzo.notification.application.port.out.SaveNotificationDeliveryPort;
import com.noljo.nolzo.notification.domain.NotificationChannel;
import com.noljo.nolzo.notification.domain.NotificationDelivery;
import com.noljo.nolzo.notification.domain.NotificationDeliveryStatus;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationDeliveryStateService {

    private final LoadNotificationDeliveryPort loadNotificationDeliveryPort;
    private final SaveNotificationDeliveryPort saveNotificationDeliveryPort;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean begin(
            String deliveryKey,
            Long subscriptionId,
            Long memberId,
            Long eventId,
            Long eventScheduleId,
            String seatGrade,
            NotificationChannel channel,
            String recipient
    ) {
        NotificationDelivery delivery = loadNotificationDeliveryPort.findByDeliveryKey(deliveryKey)
                .orElseGet(() -> new NotificationDelivery(
                        deliveryKey,
                        subscriptionId,
                        memberId,
                        eventId,
                        eventScheduleId,
                        seatGrade,
                        channel,
                        recipient
                ));

        if (delivery.getStatus() == NotificationDeliveryStatus.SENT) {
            return false;
        }

        if (delivery.getId() != null) {
            delivery.markProcessing(LocalDateTime.now());
        }
        saveNotificationDeliveryPort.save(delivery);
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(String deliveryKey, LocalDateTime sentAt) {
        NotificationDelivery delivery = getByDeliveryKey(deliveryKey);
        delivery.markSent(sentAt);
        saveNotificationDeliveryPort.save(delivery);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(String deliveryKey, String failureReason) {
        NotificationDelivery delivery = getByDeliveryKey(deliveryKey);
        delivery.markFailed(failureReason);
        saveNotificationDeliveryPort.save(delivery);
    }

    private NotificationDelivery getByDeliveryKey(String deliveryKey) {
        return loadNotificationDeliveryPort.findByDeliveryKey(deliveryKey)
                .orElseThrow(() -> new IllegalStateException(
                        "NotificationDelivery를 찾을 수 없습니다. deliveryKey=" + deliveryKey
                ));
    }
}
