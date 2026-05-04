package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

// 가장 오래된 메시지 제거 전략
@Slf4j
public class DropOldestStrategy implements BackpressureStrategy {

    private final AtomicLong dropCount = new AtomicLong(0);

    @Override
    public void onFull(BlockingQueue<Message> queue, Message message) {

        // 가장 오래된 메시지 제거 후 새 메시지 추가
        Message dropped = queue.poll();

        if(Objects.nonNull(dropped)) {
            this.dropCount.incrementAndGet();
            log.warn("[DropOldestStrategy] 오래된 메시지 드랍. 총 드랍 수 : {}", this.dropCount.get());
        }

        queue.offer(message);
    }

    @Override
    public long getDropCount() {
        return this.dropCount.get();
    }
}
