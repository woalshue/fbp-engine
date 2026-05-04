package com.fbp.engine.core;

import com.fbp.engine.message.Message;

import java.util.concurrent.BlockingQueue;

// 백프레셔 전략 인터페이스
public interface BackpressureStrategy {

    // 큐가 가득 찼을 때 메시지를 어떻게 처리할 지 결정
    // @return 큐에 넣을 메시지 (널이면 드랍)
    void onFull(BlockingQueue<Message> queue, Message message);

    // 드롭된 메시지 수 리턴
    long getDropCount();
}