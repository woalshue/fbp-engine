package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class GeneratorNode extends AbstractNode {

    // 노드 ID를 받아 저장
    public GeneratorNode(String id) {
        super(id);
        addOutputPort("out");
    }

    // 주어진 key-value로 새 Message 생성하고 OutputPort의 send()로 전송
    public void generate(String key, Object value) {

        if (Objects.isNull(key) || key.isBlank() || Objects.isNull(value)) {
            throw new IllegalArgumentException();
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put(key, value);

        // 새 메시지 생성 (ID, Timestamp 자동 생성)
        Message message = new Message(payload);

        // 연결된 모든 Connection으로 메시지 밀어냄
        send("out", message);
    }

    @Override
    protected void onProcess(Message message) {

    }
}