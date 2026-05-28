package com.fbp.engine.metrics.collector;

import lombok.RequiredArgsConstructor;
import org.HdrHistogram.Histogram;

import java.util.concurrent.atomic.LongAdder;

@RequiredArgsConstructor
public class CrossEngineAggregator {

    private final String wireId;

    private final LongAdder published = new LongAdder();
    private final LongAdder received = new LongAdder();
    // RTT latency 히스토그램 - 최대 10초, 유효숫자 3자리
    private final Histogram rttHistogram = new Histogram(10_000L, 3);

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
        double rttAvg;
        long rttP99;
        synchronized (this.rttHistogram) {
            long count = this.rttHistogram.getTotalCount();
            rttAvg = count > 0 ? this.rttHistogram.getMean() : 0.0;
            rttP99 = count > 0 ? this.rttHistogram.getValueAtPercentile(99.0) : 0L;
        }
        return new Snapshot(this.wireId, this.published.sum(), this.received.sum(), rttAvg, rttP99);
    }

    public record Snapshot(
            String wireId,
            long published,
            long received,
            double rttAvgMs,
            long rttP99Ms
    ) {}
}