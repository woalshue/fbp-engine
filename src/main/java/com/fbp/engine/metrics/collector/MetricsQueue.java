package com.fbp.engine.metrics.collector;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

// lock-free MPAC 큐 - Hot Path에서 매트릭 이벤트를 받아 Cold Path로 전달
// 큐가 가득 차면 드랍 (메시지 처리 절대 블로킹 안 함)
@Slf4j
public class MetricsQueue {

    private final ConcurrentLinkedQueue<MetricsEvent> queue = new ConcurrentLinkedQueue<>();
    private final AtomicInteger size = new AtomicInteger(0);
    private final LongAdder dropCount = new LongAdder();
    private final int maxSize;

    public MetricsQueue(int maxSize) {

        this.maxSize = maxSize;
    }

    // Hot Path에서 호출 - 절대 블로킹 안 함
    public boolean offer(MetricsEvent event) {

        if (this.size.get() >= this.maxSize) {
            this.dropCount.increment();
            log.debug("[MetricsQueue] 큐 가득 참 - 이벤트 드랍. 총 드랍: {}", this.dropCount.sum());

            return false;
        }

        this.queue.offer(event);
        this.size.incrementAndGet();

        return true;
    }

    // Cold Path에서 호출 - 배치로 꺼냄
    public List<MetricsEvent> drain(int maxBatch) {

        List<MetricsEvent> batch = new ArrayList<>(maxBatch);
        MetricsEvent event;
        int count = 0;

        while (count < maxBatch && Objects.nonNull(event = this.queue.poll())) {
            batch.add(event);
            this.size.decrementAndGet();
            count++;
        }

        return batch;
    }

    public int size() {
        return this.size.get();
    }

    public long getDropCount() {
        return this.dropCount.sum();
    }

    public boolean isEmpty() {
        return this.queue.isEmpty();
    }
}