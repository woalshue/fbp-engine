package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;

@Slf4j
public class BackpressureConnection extends LocalConnection {

    @Getter
    private volatile BackpressureStrategy strategy;

    // Block 전략 (기본) - 용량 지정
    public BackpressureConnection(String id, int capacity) {
        super(id, capacity);
        this.strategy = null; // null이면 Block (기본 BlockingQueue 동작)
    }

    // 전략 지정
    public BackpressureConnection(String id, int capacity, BackpressureStrategy strategy) {
        super(id, capacity);
        this.strategy = strategy;
    }

    // 런타임 전략 전환
    public void setStrategy(BackpressureStrategy strategy) {
        this.strategy = strategy;
        log.info("[BackpressureConnection] 전략 변경: {}",
                Objects.isNull(strategy) ? "Block" : strategy.getClass().getSimpleName());
    }

    @Override
    public void deliver(Message message) {
        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        // strategy가 null이면 Block (기본 BlockingQueue.put() 동작)
        if (Objects.isNull(this.strategy)) {
            super.deliver(message); // 기존 put() - 가득 차면 대기
            return;
        }

        // 큐가 가득 찼으면 전략 적용
        BlockingQueue<Message> buffer = this.getBuffer();
        if (buffer.remainingCapacity() == 0) { // 가득 찼으면
            this.strategy.onFull(buffer, message);
        } else {
            // 큐가 가득 차지 않은 경우 -> 바로 넣음 (offer)
            buffer.offer(message);
        }
    }
}