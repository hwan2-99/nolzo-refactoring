package com.noljo.nolzo.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.noljo.nolzo.notification.adapter.out.persistence.NotificationDeliveryPersistenceAdapter;
import com.noljo.nolzo.notification.domain.NotificationChannel;
import com.noljo.nolzo.notification.domain.NotificationDelivery;
import com.noljo.nolzo.notification.domain.NotificationDeliveryStatus;
import com.noljo.nolzo.notification.repository.NotificationDeliveryRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@ActiveProfiles("test")
@Import({NotificationDeliveryStateService.class, NotificationDeliveryPersistenceAdapter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class NotificationDeliveryStateServiceTest {

    private static final String DELIVERY_KEY = "seat-available:1:10:100:2026-05-04T12:00:7";

    @Autowired
    private NotificationDeliveryStateService notificationDeliveryStateService;

    @Autowired
    private NotificationDeliveryRepository notificationDeliveryRepository;

    @AfterEach
    void cleanUp() {
        notificationDeliveryRepository.deleteAll();
    }

    @Test
    void 발송을_시작하면_processing_상태와_단일_이력을_생성한다() {
        boolean shouldSend = begin();

        NotificationDelivery delivery = notificationDeliveryRepository.findByDeliveryKey(DELIVERY_KEY)
                .orElseThrow();
        assertThat(shouldSend).isTrue();
        assertThat(delivery.getStatus()).isEqualTo(NotificationDeliveryStatus.PROCESSING);
        assertThat(delivery.getAttemptCount()).isEqualTo(1);
        assertThat(notificationDeliveryRepository.count()).isEqualTo(1);
    }

    @Test
    void 성공한_deliveryKey는_다시_발송하지_않는다() {
        begin();
        notificationDeliveryStateService.markSent(DELIVERY_KEY, LocalDateTime.now());

        boolean shouldSend = begin();

        assertThat(shouldSend).isFalse();
        assertThat(notificationDeliveryRepository.count()).isEqualTo(1);
        assertThat(notificationDeliveryRepository.findByDeliveryKey(DELIVERY_KEY).orElseThrow().getStatus())
                .isEqualTo(NotificationDeliveryStatus.SENT);
    }

    @Test
    void 실패한_발송은_같은_deliveryKey와_이력을_사용해_재시도한다() {
        begin();
        notificationDeliveryStateService.markFailed(DELIVERY_KEY, "provider timeout");

        boolean shouldSend = begin();

        NotificationDelivery delivery = notificationDeliveryRepository.findByDeliveryKey(DELIVERY_KEY)
                .orElseThrow();
        assertThat(shouldSend).isTrue();
        assertThat(delivery.getStatus()).isEqualTo(NotificationDeliveryStatus.PROCESSING);
        assertThat(delivery.getAttemptCount()).isEqualTo(2);
        assertThat(notificationDeliveryRepository.count()).isEqualTo(1);
    }

    private boolean begin() {
        return notificationDeliveryStateService.begin(
                DELIVERY_KEY,
                7L,
                8L,
                1L,
                10L,
                "1구역",
                NotificationChannel.EMAIL,
                "user@example.com"
        );
    }
}
