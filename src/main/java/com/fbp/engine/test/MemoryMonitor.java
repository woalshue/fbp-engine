package com.fbp.engine.test;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

// 주기적 메모리 사용량 기록
@Slf4j
@RequiredArgsConstructor
public class MemoryMonitor {

    private final long intervalMs;
    private final List<Long> heapUsages = new ArrayList<>();
    private ScheduledExecutorService scheduler;

    public void start() {
        this.scheduler = Executors.newSingleThreadScheduledExecutor();
        this.scheduler.scheduleAtFixedRate(this::record, 0, this.intervalMs, TimeUnit.MILLISECONDS);

        log.info("[MemoryMonitor] 시작 - 측정 간격: {}ms", this.intervalMs);
    }

    public void stop() {
        if(Objects.nonNull(this.scheduler) && !this.scheduler.isShutdown()) {
            this.scheduler.shutdownNow();
        }

        log.info("[MemoryMonitor] 종료 - 총 {}회 측정", this.heapUsages.size());
    }

    private void record() {
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        this.heapUsages.add(used);

        log.debug("[MemoryMonitor] 힙 사용량: {}MB", used / 1024 / 1024);
    }

    // 단조 증가 여부 확인 - true면 메모리 누수 의심해야함
    public boolean isMonotonicallyIncreasing() {
        if(this.heapUsages.size() < 2) {
            return false;
        }

        // 처음 20프로 제외 (JVM 워밍업)
        int skipCount = this.heapUsages.size() / 5;
        List<Long> stable = this.heapUsages.subList(skipCount, this.heapUsages.size());

        long min = Collections.min(stable);
        long max = Collections.max(stable);

        // 최대값이 최솟값의 2배 이상이면 단조 증가로 판단
        return max > min * 2;
    }

    public List<Long> getHeapUsages() {
        return Collections.unmodifiableList(this.heapUsages);
    }

    public long getMaxHeapUsageMb() {
        return this.heapUsages.isEmpty() ? 0 : Collections.max(this.heapUsages) / 1024 / 1024;
    }

    public long getMinHeapUsageMb() {
        return this.heapUsages.isEmpty() ? 0 : Collections.min(this.heapUsages) / 1024 / 1024;
    }
}