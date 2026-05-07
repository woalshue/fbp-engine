package com.fbp.engine.core;

import com.fbp.engine.message.Message;

public interface Connection {

    String getId();

    InputPort getTarget();

    void setTarget(InputPort target);

    void deliver(Message message);

    Message poll();

    int getBufferSize();

    // LocalConnection은 close() 필요 없으므로 default 메서드로 빈 기본 구현 (아무것도 안 함)
    default void close() {}

    // LocalConnection은 기본 구현
    default void resubscribe() throws Exception {}
}
