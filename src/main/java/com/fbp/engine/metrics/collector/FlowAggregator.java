package com.fbp.engine.metrics.collector;

import lombok.RequiredArgsConstructor;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

// 플로우별 메트릭 집계
@RequiredArgsConstructor
public class FlowAggregator {

    private final String flowId;
    private final String transport;

    private final LongAdder processed = new LongAdder();
    private final LongAdder errors = new LongAdder();

    // 처리량 계산용
    private final AtomicLong lastSnapshotTime = new AtomicLong(System.currentTimeMillis());
    private final AtomicLong lastSnapshotProcessed = new AtomicLong(0);

    // 종단 지연 합계/카운트
    private final LongAdder latencySum = new LongAdder();
    private final LongAdder latencyCount = new LongAdder();

    public void recordProcessed() {
        this.processed.increment();
    }

    public void recordError() {
        this.errors.increment();
    }

    public void recordLatency(long latencyMs) {
        this.latencySum.add(latencyMs);
        this.latencyCount.increment();
    }

    public Snapshot snapshot() {
        long now = System.currentTimeMillis();
        long totalProcessed = this.processed.sum();
        long elapsed = now - this.lastSnapshotTime.get();
        long delta = totalProcessed - this.lastSnapshotProcessed.get();

        // 처리량 (msg/sec) - 슬라이딩 윈도우
        double throughput = elapsed > 0
                ? (delta * 1000.0 / elapsed)
                : 0;

        // 평균 종단 지연
        long count = this.latencyCount.sum();
        double avgLatency = count > 0
                ? (double) this.latencySum.sum() / count
                : 0;

        // 에러율
        double errorRate = totalProcessed > 0
                ? (double) this.errors.sum() / totalProcessed * 100.0
                : 0;

        // 스냅샷 기준점 갱신
        this.lastSnapshotTime.set(now);
        this.lastSnapshotProcessed.set(totalProcessed);

        return new Snapshot(
                this.flowId,
                this.transport,
                totalProcessed,
                this.errors.sum(),
                throughput,
                avgLatency,
                errorRate
        );
    }

    public record Snapshot(
            String flowId,
            String transport,
            long processed,
            long errors,
            double throughput,
            double avgLatencyMs,
            double errorRate
    ) {}
}