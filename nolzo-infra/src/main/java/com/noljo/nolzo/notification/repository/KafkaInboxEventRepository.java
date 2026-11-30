package com.noljo.nolzo.notification.repository;

import com.noljo.nolzo.notification.domain.KafkaInboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KafkaInboxEventRepository extends JpaRepository<KafkaInboxEvent, Long> {

    boolean existsByConsumerNameAndMessageId(String consumerName, Long messageId);
}
