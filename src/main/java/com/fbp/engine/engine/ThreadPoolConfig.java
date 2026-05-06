package com.fbp.engine.engine;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

// 스레드 풀 설정 (core size, max size, queue capacity)
@Slf4j
@Getter
@RequiredArgsConstructor
public class ThreadPoolConfig {

    private final int corePoolSize;
    private final int maxPoolSize;
    private final int queueCapacity;
    private ThreadPoolExecutor executor;

    public ThreadPoolExecutor build() {

        this.executor = new ThreadPoolExecutor(
                this.corePoolSize,
                this.maxPoolSize,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(this.queueCapacity),
                new ThreadPoolExecutor.CallerRunsPolicy() // 큐 가득 차면 호출 스레드가 실행
        );

        log.info("[ThreadPoolConfig] 스레드풀 생성 - core: {}, max: {}, queue: {}",
                this.corePoolSize, this.maxPoolSize, this.queueCapacity);

        return this.executor;
    }

    // 런타임에 코어 스레드 수 동적 조절
    public void setCorePoolSize(int size) {

        if(Objects.nonNull(this.executor)) {
            this.executor.setCorePoolSize(size);

            log.info("[ThreadPoolConfig] 코어 스레드 수 변경: {}", size);
        }
    }

    // 현재 활성 스레드 수
    public int getActiveThreadCount() {
        return Objects.nonNull(this.executor) ? this.executor.getActiveCount() : 0;
    }

    // 현재 큐 적체량
    public int getQueueSize() {
        return Objects.nonNull(this.executor) ? this.executor.getQueue().size() : 0;
    }

    public void shutdown() {

        if(Objects.nonNull(this.executor) && !this.executor.isShutdown()) {
            this.executor.shutdown();
            log.info("[ThreadPoolConfig] 스레드풀 종료");
        }
    }
}