package com.noljo.nolzo.outbox.application.port.out;

import java.time.Duration;

public interface RecordOutboxPublishMetricsPort {

    void recordSuccess(Duration duration);

    void recordFailure(Duration duration);

    void recordDead();
}
