package com.fbp.engine.test;

import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

// 대량 메시지 생성 및 처리량 측정
@Slf4j
@RequiredArgsConstructor
public class LoadTester {

    private final Node targetNode;
    private final int messageCount;
    private final int threadCount;

    private final AtomicLong successCount = new AtomicLong(0);
    private final AtomicLong errorCount = new AtomicLong(0);
    private final List<Long> latencies = new CopyOnWriteArrayList<>();

    public PerformanceResult run() throws InterruptedException {
        log.info("[LoadTester] 부하 테스트 시작 - 메시지: {}건, 스레드: {}개", this.messageCount, this.threadCount);

        ExecutorService executor = Executors.newFixedThreadPool(this.threadCount);
        CountDownLatch latch = new CountDownLatch(this.messageCount);

        long start = System.currentTimeMillis();

        for(int i = 0; i < this.messageCount; i++) {
            final int seq = i;

            executor.submit(() -> {
                try {
                    long msgStart = System.currentTimeMillis();

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("seq", seq);
                    payload.put("value", Math.random() * 100);
                    payload.put("timestamp", System.currentTimeMillis());

                    this.targetNode.process(new Message(payload));

                    this.latencies.add(System.currentTimeMillis() - msgStart);
                    this.successCount.incrementAndGet();
                } catch (Exception e) {
                    this.errorCount.incrementAndGet();
                    log.warn("[LoadTester] 메시지 처리 실패: {}", e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(60, TimeUnit.SECONDS);
        executor.shutdown();

        long elapsed = System.currentTimeMillis() - start;

        // 평균 지연 시간
        double avgLatency = this.latencies.stream()
                .mapToLong(l -> l)
                .average()
                .orElse(0);

        // P99 지연 시간
        List<Long> sorted = new ArrayList<>(this.latencies);
        Collections.sort(sorted);
        double p99Latency = sorted.isEmpty() ? 0 : sorted.get((int) (sorted.size() * 0.99));

        PerformanceResult result = new PerformanceResult(
                this.messageCount, this.successCount.get(), this.errorCount.get(), elapsed, avgLatency, p99Latency);

        log.info("[LoadTester] 완료 - {}", result);

        return result;
    }
}