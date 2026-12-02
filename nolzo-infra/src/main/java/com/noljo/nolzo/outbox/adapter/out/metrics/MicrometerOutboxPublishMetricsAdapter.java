package com.noljo.nolzo.outbox.adapter.out.metrics;

import com.noljo.nolzo.outbox.application.port.out.RecordOutboxPublishMetricsPort;
import com.noljo.nolzo.outbox.domain.OutboxEventStatus;
import com.noljo.nolzo.outbox.repository.OutboxEventRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class MicrometerOutboxPublishMetricsAdapter implements RecordOutboxPublishMetricsPort {

    private final Counter publishSuccessCounter;
    private final Counter publishFailureCounter;
    private final Counter deadCounter;
    private final Timer publishLatency;

    public MicrometerOutboxPublishMetricsAdapter(
            MeterRegistry meterRegistry,
            OutboxEventRepository outboxEventRepository
    ) {
        this.publishSuccessCounter = Counter.builder("outbox.publish.success")
                .description("성공적으로 발행된 Outbox 이벤트 수")
                .register(meterRegistry);
        this.publishFailureCounter = Counter.builder("outbox.publish.failure")
                .description("발행에 실패한 Outbox 이벤트 수")
                .register(meterRegistry);
        this.deadCounter = Counter.builder("outbox.dead")
                .description("최대 재시도 횟수를 초과한 Outbox 이벤트 수")
                .register(meterRegistry);
        this.publishLatency = Timer.builder("outbox.publish.latency")
                .description("Kafka ACK 확인을 포함한 Outbox 발행 시간")
                .publishPercentileHistogram()
                .register(meterRegistry);

        registerStatusGauge(meterRegistry, outboxEventRepository, OutboxEventStatus.PENDING);
        registerStatusGauge(meterRegistry, outboxEventRepository, OutboxEventStatus.PROCESSING);
        registerStatusGauge(meterRegistry, outboxEventRepository, OutboxEventStatus.FAILED);
        registerStatusGauge(meterRegistry, outboxEventRepository, OutboxEventStatus.DEAD);
    }

    private void registerStatusGauge(
            MeterRegistry meterRegistry,
            OutboxEventRepository repository,
            OutboxEventStatus status
    ) {
        Gauge.builder("outbox.events", repository, target -> target.countByStatus(status))
                .tag("status", status.name().toLowerCase())
                .description("상태별 Outbox 이벤트 수")
                .register(meterRegistry);
    }

    @Override
    public void recordSuccess(Duration duration) {
        publishSuccessCounter.increment();
        publishLatency.record(duration);
    }

    @Override
    public void recordFailure(Duration duration) {
        publishFailureCounter.increment();
        publishLatency.record(duration);
    }

    @Override
    public void recordDead() {
        deadCounter.increment();
    }
}
