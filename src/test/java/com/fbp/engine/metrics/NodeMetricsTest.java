package com.fbp.engine.metrics;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NodeMetricsTest {

    private NodeMetrics metrics;

    @BeforeEach
    void setUp() {
        this.metrics = new NodeMetrics("test-node");
    }

    @Test
    @DisplayName("초기값 - 생성 직후 모든 카운터가 0")
    void initValueTest() {
        assertEquals(0, this.metrics.getProcessedCount());
        assertEquals(0, this.metrics.getErrorCount());
        assertEquals(0.0, this.metrics.getAvgTimeMs());
    }

    @Test
    @DisplayName("increment - 처리 건수, 에러 건수 증가")
    void incrementTest() {
        this.metrics.increment(1000L, true);
        this.metrics.increment(1000L, false);

        assertEquals(2, this.metrics.getProcessedCount());
        assertEquals(1, this.metrics.getErrorCount());
    }

    @Test
    @DisplayName("평균 계산 - 처리 시간 합계 / 처리 건수 = 평균")
    void avgCalculationTest() {
        this.metrics.increment(1_000_000L, true); // 1ms
        this.metrics.increment(3_000_000L, true); // 3ms

        assertEquals(2.0, this.metrics.getAvgTimeMs());
    }

    @Test
    @DisplayName("스냅샷 - 현재 메트릭의 불변 스냅샷 반환")
    void snapshotTest() {
        this.metrics.increment(1_000_000L, true); // 1ms
        this.metrics.increment(1_000_000L, false); // 3ms

        NodeMetrics.Snapshot snapshot = this.metrics.snapshot();

        assertEquals("test-node", snapshot.nodeId());
        assertEquals(2, snapshot.processed());
        assertEquals(1, snapshot.errors());
        assertEquals(1.0, snapshot.avgTimeMs());

        // 스냅샷 후 추가 기록해도 스냅샷은 안 변함
        this.metrics.increment(1_000_000L, true);
        assertEquals(2, snapshot.processed()); // 여전히 2
    }
}