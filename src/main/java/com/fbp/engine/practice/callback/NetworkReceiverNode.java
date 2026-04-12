package com.fbp.engine.practice.callback;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.message.Message;

import java.util.HashMap;
import java.util.Map;

public class NetworkReceiverNode extends AbstractNode implements MessageListener {

    public NetworkReceiverNode(String id) {
        super(id);
    }

    @Override
    public void onMessage(String source, byte[] payload) {

        try {
            // 외부 데이터를 문자열 등으로 변환
            String data = new String(payload);

            // Message 객체 생성
            Message message = new Message(new HashMap<>(Map.of(
                    "source", source,
                    "payload", payload,
                    "timestamp", System.currentTimeMillis()
            )));

            // 연결된 다음 노드로 전송
            System.out.printf("[%s] 외부 데이터 수신 -> FBP 메시지 변환 전송", getId());
            send("out", message);
        } catch (Exception e) {
            System.out.printf("[%s] 네트워크 에러 발생: %s", getId(), e.getMessage());
        }
    }

    @Override
    protected void onProcess(Message message) {

    }
}