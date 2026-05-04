package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.BlockingQueue;

// 큐가 가득 차면 생산자 스레드가 대기 (기본 블로킹 큐 동작)
@Slf4j
public class BlockStrategy implements BackpressureStrategy {

    @Override
    public void onFull(BlockingQueue<Message> queue, Message message) {

        try {
            // 공간이 생길 때까지 대기
            queue.put(message);
            log.debug("[BlockStrategy] 큐 공간 확보 후 메시지 추가");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[BlockStrategy] 인터럽트 발생");
        }
    }

    @Override
    public long getDropCount() {
        return 0; // Block 전략은 드랍 없음
    }
}
