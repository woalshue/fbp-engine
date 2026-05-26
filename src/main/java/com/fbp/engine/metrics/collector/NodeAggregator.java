package com.fbp.engine.metrics.collector;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.HdrHistogram.Histogram;

import java.util.concurrent.atomic.LongAdder;

// 노드별 메트릭 집계
// LongAdder + HdrHistogram
@Slf4j
@RequiredArgsConstructor
public class NodeAggregator {

    private final String nodeId;
    private final String nodeType;

    // 카운터 - LongAdder로 contention 분산
    private final LongAdder inCount = new LongAdder();
    private final LongAdder outCount = new LongAdder();
    private final LongAdder inBytes = new LongAdder();
    private final LongAdder outBytes = new LongAdder();
    private final LongAdder errorCount = new LongAdder();

    // 처리 시간 - HdrHistogram으로 백분위수 계산
    // 최대 3600초(3,600,000,000,000 나노초), 유효숫자 3자리
    private final Histogram processingTimeHistogram = new Histogram(3_600_000_000_000L, 3);

    public void recordIn(long bytes) {
        this.inCount.increment();
        this.inBytes.add(bytes);
    }

    public void recordOut(long bytes) {
        this.outCount.increment();
        this.outBytes.add(bytes);
    }

    public void recordProcessing(long elapsedNanos) {
        synchronized (this.processingTimeHistogram) {
            this.processingTimeHistogram.recordValue(elapsedNanos);
        }
    }

    public void recordError() {
        this.errorCount.increment();
    }

    public Snapshot snapshot() {
        long avgTimeMs;
        long p99TimeMs;

        synchronized (this.processingTimeHistogram) {
            long totalCount = this.processingTimeHistogram.getTotalCount();
            avgTimeMs = totalCount > 0
                    ? (long) (this.processingTimeHistogram.getMean() / 1_000_000)
                    : 0;
            p99TimeMs = this.processingTimeHistogram.getValueAtPercentile(99.0) / 1_000_000;
        }

        return new Snapshot(
                this.nodeId,
                this.nodeType,
                this.inCount.sum(),
                this.outCount.sum(),
                this.inBytes.sum(),
                this.outBytes.sum(),
                avgTimeMs,
                p99TimeMs,
                this.errorCount.sum()
        );
    }

    public record Snapshot(
            String nodeId,
            String nodeType,
            long inCount,
            long outCount,
            long inBytes,
            long outBytes,
            long avgTimeMs,
            long p99TimeMs,
            long errorCount
    ) {}
}