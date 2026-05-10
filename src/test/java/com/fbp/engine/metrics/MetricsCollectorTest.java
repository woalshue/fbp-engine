package com.fbp.engine.metrics;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MetricsCollectorTest {

    private MetricsCollector collector;

    @BeforeEach
    void setUp() {
        this.collector = new MetricsCollector();
    }

    @Test
    @DisplayName("처리 건수 기록 - recordProcessing 호출 후 처리 건수 증가")
    void recordProcessingTest() {
        this.collector.recordProcessing("node1", 1000L, true);
        this.collector.recordProcessing("node1", 2000L, true);

        assertEquals(2, this.collector.getNodeMetrics("node1").processed());
    }

    @Test
    @DisplayName("에러 건수 기록 - 실패로 기록 시 에러 카운트 증가")
    void errorCountTest() {
        this.collector.recordProcessing("node1", 1000L, true);
        this.collector.recordProcessing("node1", 1000L, false);

        assertEquals(1, this.collector.getNodeMetrics("node1").errors());
    }

    @Test
    @DisplayName("평균 처리 시간 - 여러 번 기록 후 평균 처리 시간 계산이 정확함")
    void avgTimeTest() {
        this.collector.recordProcessing("node1", 1_000_000L, true); // 1ms
        this.collector.recordProcessing("node1", 3_000_000L, true); // 3ms

        assertEquals(2.0, this.collector.getNodeMetrics("node1").avgTimeMs());
    }

    @Test
    @DisplayName("멀티스레드 안전성 - 10개 스레드에서 동시에 기록해도 카운트가 정확함")
    void multiThreadSafetyTest() throws InterruptedException {

        // 스레드 10개 생성 -> 각 스레드가 100번씩 작업 -> 전부 끝날 떄까지 기다린 후 검증
        int threadCount = 10;
        int callsPerThread = 100;

        // 스레드 10개 끝날 때까지 기다리는 카운터 (초기값 10)
        CountDownLatch latch = new CountDownLatch(threadCount);

        // 스레드 풀 (스레드 10개 생성. 작업 대신 실행해줌)
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                // 각 스레드가 100번 호출
                for (int j = 0; j < callsPerThread; j++) {
                    collector.recordProcessing("node1", 1000L, true);
                }

                latch.countDown(); // 각 스레드 끝날 때 카운트 1 감소
            });
        }

        latch.await(); // 메인 스레드는 여기서 대기 (카운트 0 될 때까지 멈춤)
        executor.shutdown(); // 스레드 풀 종료

        // 총 호출 횟수 : 스레드 10개 * 100번 = 1000번
        assertEquals(threadCount * callsPerThread, this.collector.getNodeMetrics("node1").processed());
    }

    @Test
    @DisplayName("노드별 분리 - 서로 다른 노드의 메트릭이 독립적으로 관리됨")
    void nodeIsolationTest() {
        this.collector.recordProcessing("node1", 1000L, true);
        this.collector.recordProcessing("node1", 1000L, false);
        this.collector.recordProcessing("node2", 2000L, true);

        assertEquals(2, this.collector.getNodeMetrics("node1").processed());
        assertEquals(1, this.collector.getNodeMetrics("node1").errors());
        assertEquals(1, this.collector.getNodeMetrics("node2").processed());
        assertEquals(0, this.collector.getNodeMetrics("node2").errors());
    }

    @Test
    @DisplayName("리셋 - 매트릭 초기화 후 카운트가 0")
    void resetTest() {
        this.collector.recordProcessing("node1", 1000L, true);
        this.collector.recordProcessing("node1", 1000L, false);

        assertEquals(2, this.collector.getNodeMetrics("node1").processed());
        assertEquals(1, this.collector.getNodeMetrics("node1").errors());

        this.collector.reset("node1");

        assertEquals(0, this.collector.getNodeMetrics("node1").processed());
        assertEquals(0, this.collector.getNodeMetrics("node1").errors());
    }

    @Test
    @DisplayName("존재하지 않는 노드 - 미등록 노드 id로 조회 시 null")
    void notExistNodeTest() {
        assertNull(this.collector.getNodeMetrics("unknown"));
    }
}