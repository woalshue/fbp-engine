package com.fbp.engine.node;

import com.fbp.engine.core.AbstractNode;
import com.fbp.engine.core.Node;
import com.fbp.engine.message.Message;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

// 에러 메시지 수신 및 처리 (로깅, 재시도 등)
@Slf4j
public class ErrorHandlerNode extends AbstractNode {

    private final int maxRetries;
    private final Node targetNode; // 재시도 할 원래 노드

    public ErrorHandlerNode(String id, Node targetNode, int maxRetries) {
        super(id);
        this.maxRetries = maxRetries;
        this.targetNode = targetNode;

        addInputPort("in");
        addOutputPort("out"); // 재시도 성공 시
        addOutputPort("deadLetter"); // 재시도 초과 시
    }

    @Override
    protected void onProcess(Message message) {

        if (Objects.isNull(message)) {
            throw new IllegalArgumentException("message가 null입니다.");
        }

        // 에러 메시지에서 원본 페이로드 추출
        Map<String, Object> originalPayload = message.get("originalPayload");

        if (Objects.isNull(originalPayload)) {
            log.error("[{}] 원본 페이로드가 없습니다.", getId());
            send("deadLetter", message);
            return;
        }

        Message originalMessage = new Message(new HashMap<>(originalPayload));

        // 재시도 로직
        int attempts = 0;

        while (attempts < this.maxRetries) {
            try {
                attempts++;
                log.info("[{}] 재시도 {}/{}: nodeId = {}", getId(), attempts, this.maxRetries, message.get("nodeId"));

//                this.targetNode.process(originalMessage);
                this.targetNode.processWithException(originalMessage); // 변경함

                // 재시도 성공
                log.info("[{}] 재시도 성공: {}/{}", getId(), attempts, this.maxRetries);
                send("out", originalMessage);
                return;
            } catch (Exception e) {
                log.warn("[{}] 재시도 실패 {}/{}", getId(), attempts, this.maxRetries);
            }
        }

        // 재시도 초과 -> DeadLetterNode로 전달
        log.error("[{}] 최대 재시도 횟수 초과 -> deadLetter로 전달", getId());
        send("deadLetter", message);
    }
}
