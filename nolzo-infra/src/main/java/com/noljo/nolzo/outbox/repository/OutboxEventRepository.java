package com.noljo.nolzo.outbox.repository;

import com.noljo.nolzo.outbox.domain.OutboxEvent;
import com.noljo.nolzo.outbox.domain.OutboxEventStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query("""
            select event
            from OutboxEvent event
            where event.status = :pending
               or (event.status = :failed and (event.nextAttemptAt is null or event.nextAttemptAt <= :now))
               or (event.status = :processing and event.processingStartedAt <= :processingTimeoutThreshold)
            order by event.id asc
            """)
    List<OutboxEvent> findPublishableEvents(
            @Param("pending") OutboxEventStatus pending,
            @Param("failed") OutboxEventStatus failed,
            @Param("processing") OutboxEventStatus processing,
            @Param("now") LocalDateTime now,
            @Param("processingTimeoutThreshold") LocalDateTime processingTimeoutThreshold,
            Pageable pageable
    );

    long countByStatus(OutboxEventStatus status);
}
