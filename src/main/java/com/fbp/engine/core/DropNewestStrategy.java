package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

// 새 메시지 버림 전략
@Slf4j
public class DropNewestStrategy implements BackpressureStrategy {

    private final AtomicLong dropCount = new AtomicLong(0);

    @Override
    public void onFull(BlockingQueue<Message> queue, Message message) {

        // 새 메시지를 버림
        this.dropCount.incrementAndGet();
        log.warn("[DropNewestStrategy] 새 메시지 드랍. 총 드랍 수 : {}", this.dropCount.get());
    }

    @Override
    public long getDropCount() {
        return this.dropCount.get();
    }
}
