package com.noljo.nolzo.event.scheduler;

import com.noljo.nolzo.event.application.port.out.EventViewCountPort;
import com.noljo.nolzo.event.service.EventViewCountBatchService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventViewCountScheduler {

    private final EventViewCountPort eventViewCountPort;
    private final EventViewCountBatchService eventViewCountBatchService;

    @Scheduled(fixedDelayString = "${app.event.view-count.sync-delay-ms:10000}")
    @SchedulerLock(
            name = "eventViewCountScheduler.sync",
            lockAtMostFor = "PT30S",
            lockAtLeastFor = "PT1S"
    )
    public void sync() {
        Map<Long, Long> batch = eventViewCountPort.prepareBatch();
        if (batch.isEmpty()) {
            return;
        }

        try {
            eventViewCountBatchService.apply(batch);
            eventViewCountPort.completeBatch();
        } catch (RuntimeException exception) {
            log.error("공연 조회수 DB 반영 실패 - 다음 주기에 재시도합니다. batchSize={}", batch.size(), exception);
        }
    }
}
