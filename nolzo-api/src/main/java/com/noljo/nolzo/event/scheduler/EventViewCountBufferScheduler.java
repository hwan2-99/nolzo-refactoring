package com.noljo.nolzo.event.scheduler;

import com.noljo.nolzo.event.application.port.out.EventViewCountPort;
import com.noljo.nolzo.event.service.EventViewCountBuffer;
import jakarta.annotation.PreDestroy;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventViewCountBufferScheduler {

    private final EventViewCountBuffer eventViewCountBuffer;
    private final EventViewCountPort eventViewCountPort;

    @Scheduled(fixedDelayString = "${app.event.view-count.buffer-flush-delay-ms:500}")
    public void flush() {
        Map<Long, Long> batch = eventViewCountBuffer.drain();
        if (batch.isEmpty()) {
            return;
        }

        try {
            eventViewCountPort.incrementAll(batch);
        } catch (RuntimeException exception) {
            eventViewCountBuffer.restore(batch);
            log.warn("공연 조회수 로컬 버퍼 반영 실패 - 다음 주기에 재시도합니다. batchSize={}",
                    batch.size(), exception);
        }
    }

    @PreDestroy
    public void flushBeforeShutdown() {
        flush();
    }
}
