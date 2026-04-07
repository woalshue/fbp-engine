package com.fbp.engine.node;

import com.fbp.engine.core.DefaultInputPort;
import com.fbp.engine.core.InputPort;
import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.Objects;

public class PrintNode implements Node {

    private final String id;

    @Getter
    private final InputPort inputPort;

    // 생성자 - 노드 ID 받아 저장
    public PrintNode(String id) {
        this.id = id;

        // 자기 자신(this)을 owner Node로 가지는 DefaultInputPort 생성
        this.inputPort = new DefaultInputPort("in", this);
    }

    @Override
    public String getId() {
        return this.id;
    }

    // '[노드ID] 메시지내용' 형식으로 콘솔 출력
    @Override
    public void process(Message message) {
        if(Objects.isNull(message)) {
            throw new IllegalArgumentException();
        }

        System.out.printf("[%s] %s%n", this.getId(), message.getPayload());
    }
}
