package com.fbp.engine.core;

import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;

// 임시 버퍼(디스크 등)에 저장 -> 인메모리 무제한 버퍼로 함
@Slf4j
public class OverflowBufferStrategy implements BackpressureStrategy {

    // 인메모리 무제한 버퍼
    private final List<Message> overflowBuffer = new ArrayList<>();

    @Override
    public void onFull(BlockingQueue<Message> queue, Message message) {
        this.overflowBuffer.add(message);
        log.debug("[OverflowBufferStrategy] 오버플로우 버퍼에 저장. 현재 버퍼 크기: {}", this.overflowBuffer.size());
    }

    @Override
    public long getDropCount() {
        return 0; // 드랍 없음 (버퍼에 저장)
    }

    public List<Message> getOverflowBuffer() {
        return Collections.unmodifiableList(this.overflowBuffer);
    }

    public int getOverflowCount() {
        return this.overflowBuffer.size();
    }
}
