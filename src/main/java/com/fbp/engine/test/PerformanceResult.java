package com.fbp.engine.test;

import lombok.Getter;

// 부하 테스트 결과 데이터 (throughput, latency, errors)
@Getter
public class PerformanceResult {

    private final long totalMessages;
    private final long successCount;
    private final long errorCount;
    private final long elapsedMs;
    private final double throughput; // 초당 처리 건수
    private final double avgLatencyMs; // 평균 지연 시간
    private final double p99LatencyMs; // 99th percentile 지연 시간

    public PerformanceResult(long totalMessages, long successCount, long errorCount,
                             long elapsedMs, double avgLatencyMs, double p99LatencyMs) {
        this.totalMessages = totalMessages;
        this.successCount = successCount;
        this.errorCount = errorCount;
        this.elapsedMs = elapsedMs;
        this.avgLatencyMs = avgLatencyMs;
        this.p99LatencyMs = p99LatencyMs;
        this.throughput = successCount / (elapsedMs / 1000.0);
    }

    public double getErrorRate() {
        return (double) this.errorCount / this.totalMessages * 100.0;
    }

    @Override
    public String toString() {
        return String.format(
                "[PerformanceResult] 총 메시지: %d, 성공: %d, 에러: %d, 처리량: %.2f msg/s, 평균 지연: %.2f ms, P99 지연: %.2f ms, 에러율: %.4f%%",
                this.totalMessages, this.successCount, this.errorCount, this.throughput, this.avgLatencyMs, this.p99LatencyMs, this.getErrorRate()
        );
    }
}