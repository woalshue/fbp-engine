package com.fbp.engine.node;

import com.fbp.engine.core.DefaultOutputPort;
import com.fbp.engine.core.Node;
import com.fbp.engine.core.OutputPort;
import com.fbp.engine.message.Message;
import lombok.Getter;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class GeneratorNode implements Node {

    private final String id;

    @Getter
    private final OutputPort outputPort;

    // 노드 ID를 받아 저장
    public GeneratorNode(String id) {
        this.id = id;
        this.outputPort = new DefaultOutputPort("out"); // 기본 출력 포트 이름을 out 으로 설정하여 생성 (초기화)
    }

    // 생성 시 지정한 ID 반환
    @Override
    public String getId() {
        return this.id;
    }

    // GeneratorNode는 외부 메시지를 처리하지 않으므로 빈 구현
    @Override
    public void process(Message message) {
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
        this.outputPort.send(message);
    }
}
