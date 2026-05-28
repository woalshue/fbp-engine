package com.fbp.engine.metrics.collector;

import org.HdrHistogram.Histogram;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

public class CrossEngineAggregator {

    private final String wireId;

    private final LongAdder published = new LongAdder();
    private final LongAdder received = new LongAdder();
    // RTT latency 히스토그램 - 최대 10초, 유효숫자 3자리
    private final Histogram rttHistogram = new Histogram(10_000L, 3);

    // throughput 계산용 - 마지막 snapshot 이후 delta
    private final AtomicLong snapshotPublished = new AtomicLong(0);
    private final AtomicLong snapshotTime = new AtomicLong(System.currentTimeMillis());

    public CrossEngineAggregator(String wireId) {
        this.wireId = wireId;
    }

    public void recordPublish() {
        this.published.increment();
    }

    public void recordReceive(long latencyMs) {
        this.received.increment();
        long clamped = Math.max(0, Math.min(latencyMs, 10_000L));
        synchronized (this.rttHistogram) {
            this.rttHistogram.recordValue(clamped);
        }
    }

    public Snapshot snapshot() {
        long now = System.currentTimeMillis();
        long currentPub = this.published.sum();
        long prevPub = this.snapshotPublished.getAndSet(currentPub);
        long prevTime = this.snapshotTime.getAndSet(now);
        double elapsedSec = (now - prevTime) / 1000.0;
        double throughput = elapsedSec > 0 ? (currentPub - prevPub) / elapsedSec : 0.0;

        double rttAvg;
        long rttP99;
        synchronized (this.rttHistogram) {
            long count = this.rttHistogram.getTotalCount();
            rttAvg = count > 0 ? this.rttHistogram.getMean() : 0.0;
            rttP99 = count > 0 ? this.rttHistogram.getValueAtPercentile(99.0) : 0L;
        }
        return new Snapshot(this.wireId, currentPub, this.received.sum(), rttAvg, rttP99, throughput);
    }

    public record Snapshot(
            String wireId,
            long published,
            long received,
            double rttAvgMs,
            long rttP99Ms,
            double throughputMsgPerSec
    ) {}
}