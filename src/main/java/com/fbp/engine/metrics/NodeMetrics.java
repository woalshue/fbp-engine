package com.fbp.engine.metrics;

import java.util.concurrent.atomic.AtomicLong;

// 노드 별 메트릭 데이터 (처리 건수 에러 수, 평균 처리 시간)
public class NodeMetrics {

    private final String nodeId;
    private final AtomicLong processedCount = new AtomicLong(0);
    private final AtomicLong errorCount = new AtomicLong(0); //
    private final AtomicLong totalTimeNanos = new AtomicLong(0);

    public NodeMetrics(String nodeId) {
        this.nodeId = nodeId;
    }

    // elapsedNanos: 나노초로 측정된 경과 시간
    private void increment(long elapsedNanos, boolean success) {
        this.processedCount.incrementAndGet();
        this.totalTimeNanos.addAndGet(elapsedNanos);

        if(!success) {
            this.errorCount.incrementAndGet();
        }
    }

    public void reset() {
        this.processedCount.set(0);
        this.errorCount.set(0);
        this.totalTimeNanos.set(0);
    }

    public long getProcessedCount() {
        return this.processedCount.get();
    }

    public long getErrorCount() {
        return this.errorCount.get();
    }

    public double getAvgTimeMs() {
        long count = this.processedCount.get();

        if(count == 0) {
            return 0.0;
        }

        return (this.totalTimeNanos.get() / (double) count) / 1_000_000.0;
    }

    public record Snapshot(
            String nodeId,
            long processed,
            long errors,
            double avgTimeMs
    ) {}

    // 불변 스냅샷
    public Snapshot snapshot() {
        return new Snapshot(this.nodeId, this.getProcessedCount(), getErrorCount(), getAvgTimeMs());
    }
}
