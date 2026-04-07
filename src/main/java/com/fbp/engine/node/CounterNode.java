package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.Objects;

public class CounterNode extends AbstractNode {

    // 수신 메시지 누적 카운트
    private int count = 0;

    public CounterNode(String id) {
        super(id);

        addInputPort("in");
        addOutputPort("out");
    }

    @Override
    protected void onProcess(Message message) {

        if(Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        this.count++;

        Message newMessage = message.withEntry("count", this.count);

        send("out", newMessage);
    }

    @Override
    public void shutdown() {
        System.out.printf("[%s] 총 처리 메시지: %d건", getId(), this.count);
    }
}
